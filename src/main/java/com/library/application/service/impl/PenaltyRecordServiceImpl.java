package com.library.application.service.impl;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.enums.PenaltyStatusEnum;
import com.library.application.support.UserContext;
import com.library.application.mapper.PenaltyRecordMapper;
import com.library.application.model.entity.PenaltyRecord;
import com.library.application.model.entity.Wallet;
import com.library.application.model.response.PenaltyRecordVO;
import com.library.application.service.IPaymentRecordService;
import com.library.application.service.IPenaltyRecordService;
import com.library.application.service.IWalletService;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.web.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 违约金领域服务实现（押金制）。
 *
 * <p><b>结算设计（见 DESIGN.md D12/D17）</b>：
 * 归还逾期图书时按"押金抵扣优先、钱包补足、不足挂账"的顺序结算——
 * 1. 押金抵扣部分（depositOffset，借阅服务已从押金中扣除）直接记为已付，
 *    并落一条"违约金（押金抵扣）"出账流水留痕；
 * 2. 剩余部分尝试从钱包原子扣款，余额充足 → 全部结清；
 * 3. 余额不足 → 剩余部分挂账（未支付），归还照常成功，结清前禁止再次借阅（"先清欠、后借书"）；
 * 4. pay 接口只扣剩余部分（金额 = 违约金金额 − 已付/已抵扣），不会重复计费。
 *
 * @author AlexWang
 */
@Service
public class PenaltyRecordServiceImpl extends ServiceImpl<PenaltyRecordMapper, PenaltyRecord> implements IPenaltyRecordService {

    private static final Logger log = LoggerFactory.getLogger(PenaltyRecordServiceImpl.class);

    @Autowired
    private PenaltyRecordMapper penaltyRecordMapper;

    @Autowired
    private IWalletService walletService;

    @Autowired
    private IPaymentRecordService paymentRecordService;

    /**
     * 是否存在未支付（挂账）的违约金——借阅前置校验（见 DESIGN.md D12）
     */
    @Override
    public boolean hasUnpaid(Long userId) {
        Long count = penaltyRecordMapper.selectCount(Wrappers.<PenaltyRecord>lambdaQuery()
                .eq(PenaltyRecord::getUserId, userId)
                .eq(PenaltyRecord::getStatus, PenaltyStatusEnum.UNPAID.getCode()));
        return count != null && count > 0;
    }

    /**
     * 生成违约金并结算（归还流程内调用，随归还事务提交或回滚）。
     *
     * <p>结算顺序：押金抵扣（已发生，此处记账）→ 剩余部分钱包扣款 → 不足挂账。
     * 注意：钱包扣款异常在本方法内被捕获，不向归还流程传播，因此不会触发事务回滚——
     * 归还成功 + 剩余违约金挂账是预期的业务结果。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PenaltyRecordVO createAndSettle(Long borrowId, Long userId, Long bookId, String bookTitle,
                                           int overdueDays, BigDecimal amount, BigDecimal depositOffset) {
        BigDecimal offset = depositOffset != null ? depositOffset : BigDecimal.ZERO;
        PenaltyRecord penalty = new PenaltyRecord()
                .setPenaltyNo(generatePenaltyNo())
                .setBorrowId(borrowId)
                .setUserId(userId)
                .setBookId(bookId)
                .setBookTitle(bookTitle)
                .setOverdueDays(overdueDays)
                .setAmount(amount)
                .setPaidAmount(offset)
                .setStatus(PenaltyStatusEnum.UNPAID.getCode());
        penaltyRecordMapper.insert(penalty);

        // ---- 1. 押金抵扣记账：资金已在借阅时以"押金"形式扣出，此处落违约金出账流水留痕 ----
        if (offset.compareTo(BigDecimal.ZERO) > 0) {
            Wallet wallet = walletService.getByUserId(userId);
            BigDecimal balanceAfter = wallet != null && wallet.getBalance() != null
                    ? wallet.getBalance() : BigDecimal.ZERO;
            paymentRecordService.record(userId, PaymentTypeEnum.PENALTY, PaymentDirectionEnum.OUT,
                    offset, balanceAfter, penalty.getPenaltyNo(), "押金抵扣");
        }

        // ---- 2. 剩余部分从钱包扣款；余额不足则挂账（归还流程照常推进） ----
        BigDecimal remaining = amount.subtract(offset);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            Date now = new Date();
            penalty.setStatus(PenaltyStatusEnum.PAID.getCode()).setPaidTime(now);
            penaltyRecordMapper.update(null, Wrappers.<PenaltyRecord>lambdaUpdate()
                    .set(PenaltyRecord::getStatus, PenaltyStatusEnum.PAID.getCode())
                    .set(PenaltyRecord::getPaidTime, now)
                    .eq(PenaltyRecord::getId, penalty.getId()));
        } else {
            try {
                walletService.deduct(userId, remaining, PaymentTypeEnum.PENALTY, penalty.getPenaltyNo());
                Date now = new Date();
                penalty.setPaidAmount(amount).setStatus(PenaltyStatusEnum.PAID.getCode()).setPaidTime(now);
                penaltyRecordMapper.update(null, Wrappers.<PenaltyRecord>lambdaUpdate()
                        .set(PenaltyRecord::getPaidAmount, amount)
                        .set(PenaltyRecord::getStatus, PenaltyStatusEnum.PAID.getCode())
                        .set(PenaltyRecord::getPaidTime, now)
                        .eq(PenaltyRecord::getId, penalty.getId()));
            } catch (CustomException e) {
                // 余额不足：剩余部分挂账处理（归还意愿优先，欠费后续结清）
                log.warn("违约金剩余部分挂账：钱包余额不足。penaltyNo={}, userId={}, amount={}, paidAmount={}",
                        penalty.getPenaltyNo(), userId, amount, offset);
            }
        }
        return toVO(penalty);
    }

    /**
     * 支付违约金（挂账剩余部分的结清入口，押金制）。
     *
     * <p>1. 锁行读（SELECT ... FOR UPDATE）：并发重复支付串行化——后到者锁行后
     *    看到"已支付"状态直接 409 拒绝，不触碰钱包，从根上杜绝双重扣款
     *    （此前的普通读 + 条件更新实现存在竞态：两个请求同时通过状态检查、
     *    各自原子扣款成功后，第二个请求的条件更新影响 0 行但结果被忽略，用户被重复扣款）；
     * 2. 归属校验（只能支付自己的记录）；
     * 3. 只扣剩余部分（金额 − 已付/已抵扣），杜绝押金抵扣后的重复计费；
     * 4. 原子扣款（余额不足 → 409，事务回滚，无副作用）；
     * 5. 带 status 条件的原子更新置为已支付（锁行后应必然成功，影响 0 行则异常回滚钱包扣款，防御性兜底）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PenaltyRecordVO pay(Long penaltyId) {
        Long userId = UserContext.getUserId();
        // 锁行读（必须在事务内）：与并发重复支付互斥，读到的是最新提交状态
        PenaltyRecord penalty = penaltyRecordMapper.selectByIdForUpdate(penaltyId);
        if (penalty == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "违约金记录不存在");
        }
        if (!userId.equals(penalty.getUserId())) {
            throw new CustomException(ErrorCode.FORBIDDEN, "无权操作他人的违约金记录");
        }
        if (PenaltyStatusEnum.PAID.getCode().equals(penalty.getStatus())) {
            throw new CustomException(ErrorCode.CONFLICT, "该违约金已结清，请勿重复操作");
        }

        // 只扣剩余部分：押金已抵扣的金额不再计费
        BigDecimal paid = penalty.getPaidAmount() != null ? penalty.getPaidAmount() : BigDecimal.ZERO;
        BigDecimal remaining = penalty.getAmount().subtract(paid);
        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomException(ErrorCode.CONFLICT, "该违约金已结清，请勿重复操作");
        }
        walletService.deduct(userId, remaining, PaymentTypeEnum.PENALTY, penalty.getPenaltyNo());

        Date now = new Date();
        int rows = penaltyRecordMapper.update(null, Wrappers.<PenaltyRecord>lambdaUpdate()
                .set(PenaltyRecord::getPaidAmount, penalty.getAmount())
                .set(PenaltyRecord::getStatus, PenaltyStatusEnum.PAID.getCode())
                .set(PenaltyRecord::getPaidTime, now)
                .eq(PenaltyRecord::getId, penaltyId)
                .eq(PenaltyRecord::getStatus, PenaltyStatusEnum.UNPAID.getCode()));
        if (rows == 0) {
            // 防御性兜底：锁行内不应出现，异常传播触发事务回滚（钱包扣款一并撤销）
            throw new CustomException(ErrorCode.CONFLICT, "该违约金已结清，请勿重复操作");
        }
        penalty.setPaidAmount(penalty.getAmount())
                .setStatus(PenaltyStatusEnum.PAID.getCode())
                .setPaidTime(now);
        return toVO(penalty);
    }

    /**
     * 查询当前用户的违约金记录（按生成时间倒序）
     */
    @Override
    public List<PenaltyRecordVO> listMine(boolean onlyUnpaid) {
        List<PenaltyRecord> records = penaltyRecordMapper.selectList(Wrappers.<PenaltyRecord>lambdaQuery()
                .eq(PenaltyRecord::getUserId, UserContext.getUserId())
                .eq(onlyUnpaid, PenaltyRecord::getStatus, PenaltyStatusEnum.UNPAID.getCode())
                .orderByDesc(PenaltyRecord::getCreateTime));
        return records.stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 实体转出参 VO：补充状态描述与剩余待支付金额
     */
    private PenaltyRecordVO toVO(PenaltyRecord record) {
        PenaltyRecordVO vo = new PenaltyRecordVO();
        BeanUtils.copyProperties(record, vo);
        PenaltyStatusEnum statusEnum = PenaltyStatusEnum.of(record.getStatus());
        vo.setStatusDesc(statusEnum != null ? statusEnum.getDescription() : "未知");
        BigDecimal paid = record.getPaidAmount() != null ? record.getPaidAmount() : BigDecimal.ZERO;
        vo.setPaidAmount(paid);
        vo.setRemainingAmount(record.getAmount() != null ? record.getAmount().subtract(paid) : BigDecimal.ZERO);
        return vo;
    }

    /**
     * 生成违约金流水号：PE + 时间戳（毫秒）+ 4 位随机数（penalty_no 唯一索引兜底）
     */
    private String generatePenaltyNo() {
        return "PE" + DateUtil.format(new Date(), "yyyyMMddHHmmssSSS") + RandomUtil.randomNumbers(4);
    }
}
