package com.library.application.service.impl;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.model.entity.BorrowRecord;
import com.library.application.model.entity.LibraryUser;
import com.library.application.model.enums.BorrowStatusEnum;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.enums.CardStatusEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.enums.PenaltyStatusEnum;
import com.library.application.support.UserContext;
import com.library.application.mapper.LibraryCardMapper;
import com.library.application.mapper.PenaltyRecordMapper;
import com.library.application.model.entity.LibraryCard;
import com.library.application.model.entity.PenaltyRecord;
import com.library.application.model.entity.Wallet;
import com.library.application.model.response.CancelCardVO;
import com.library.application.model.response.LibraryCardVO;
import com.library.application.service.ILibraryCardService;
import com.library.application.service.IWalletService;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.web.exception.ErrorCode;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 借书卡领域服务实现。
 *
 * <p><b>防一人多卡</b>（与防重复借阅同一模式，见 DESIGN.md D6）：
 * 预检查只做友好提示，最终防线是唯一索引 uk_card_active(active_user_id)——
 * 正常状态 active_user_id=user_id 占位，并发重复办卡只有一个能插入成功，
 * 失败者转译为 409 业务提示；注销时置 NULL 释放占位，允许再次办卡。
 *
 * <p><b>依赖方向说明</b>：本实现依赖借阅域的 BorrowRecordMapper（校验"无借阅中"）
 * 与 LibraryUserMapper（办卡校验用户存在），均为数据访问层接口而非业务服务，
 * 避免支付域与借阅域的服务层循环依赖（见 DESIGN.md 8.1）。
 *
 * @author AlexWang
 */
@Service
public class LibraryCardServiceServiceImpl extends ServiceImpl<LibraryCardMapper, LibraryCard> implements ILibraryCardService {

    @Autowired
    private LibraryCardMapper libraryCardMapper;

    @Autowired
    private BorrowRecordMapper borrowRecordMapper;

    @Autowired
    private PenaltyRecordMapper penaltyRecordMapper;

    @Autowired
    private LibraryUserMapper libraryUserMapper;

    @Autowired
    private IWalletService walletService;

    /**
     * 办卡费（配置项 library.payment.card-fee，默认 20 元）
     */
    @Value("${library.payment.card-fee:20.00}")
    private BigDecimal cardFee;

    /**
     * 办借书卡流程：
     * 1. 预检查是否已有正常卡（并发最终防线：唯一索引 uk_card_active）；
     * 2. 校验用户存在（持卡人姓名快照）；
     * 3. 原子扣办卡费（余额不足 → 409，事务回滚，无副作用）；
     * 4. 发卡（并发重复由唯一索引兜底转译）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public LibraryCardVO apply() {
        Long userId = UserContext.getUserId();
        // 预检查：已有正常卡直接拦截（并发最终防线是唯一索引 uk_card_active）
        if (getActiveCard(userId) != null) {
            throw new CustomException(ErrorCode.CONFLICT, "您已办理借书卡，请勿重复办理");
        }
        // 校验用户存在（持卡人姓名快照）
        LibraryUser user = libraryUserMapper.selectById(userId);
        if (user == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "用户不存在，请检查 X-User 请求头（token）");
        }

        String cardNo = generateCardNo();
        // 原子扣办卡费：余额不足 409，事务回滚无副作用
        walletService.deduct(userId, cardFee, PaymentTypeEnum.CARD_FEE, cardNo);

        LibraryCard card = new LibraryCard()
                .setCardNo(cardNo)
                .setUserId(userId)
                .setUserName(user.getName())
                .setStatus(CardStatusEnum.NORMAL.getCode())
                .setIssueTime(new Date())
                .setCardFee(cardFee)
                .setActiveUserId(userId);
        try {
            libraryCardMapper.insert(card);
        } catch (DuplicateKeyException e) {
            // 唯一索引拦截的并发重复办卡：转译为业务语义错误（事务回滚，办卡费自动退回）
            throw new CustomException(ErrorCode.CONFLICT, "您已办理借书卡，请勿重复办理");
        }
        return toVO(card);
    }

    /**
     * 退卡退钱流程（见 DESIGN.md D13）：
     * 1. 锁用户行（SELECT ... FOR UPDATE，见 LibraryUserMapper.selectByIdForUpdate）：
     *    与并发借书（borrow 同样先锁用户行）互斥——"无借阅中检查 → 退款清零"窗口内
     *    并发借书被阻塞排队；借书先提交则退卡锁行后快照读能看到新借阅记录，退卡被正确拒绝，
     *    防止借书押金扣款与退卡退款并发交错导致押金被冲销；
     * 2. 校验无借阅中图书（在借图书归属权未清，不能退卡）；
     * 3. 校验无未支付违约金（欠费须先结清）；
     * 4. 原子注销借书卡（带 status 条件，并发重复注销只成功一个）；
     * 5. 钱包余额全额退回原支付渠道（退款流水 type=退卡退款，余额清零）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CancelCardVO cancel() {
        Long userId = UserContext.getUserId();
        // 锁用户行（必须在事务内）：与并发借书互斥，读到的是最新提交状态
        LibraryUser user = libraryUserMapper.selectByIdForUpdate(userId);
        if (user == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "用户不存在，请检查登录状态");
        }
        LibraryCard card = getActiveCard(userId);
        if (card == null) {
            throw new CustomException(ErrorCode.CONFLICT, "您没有正常状态的借书卡");
        }

        // 在借图书归属未清，禁止退卡
        Long activeBorrows = borrowRecordMapper.selectCount(Wrappers.<BorrowRecord>lambdaQuery()
                .eq(BorrowRecord::getUserId, userId)
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode()));
        if (activeBorrows != null && activeBorrows > 0) {
            throw new CustomException(ErrorCode.CONFLICT, "存在借阅中的图书，请先归还后再退卡");
        }
        // 欠费须先结清，禁止退卡
        Long unpaidPenalties = penaltyRecordMapper.selectCount(Wrappers.<PenaltyRecord>lambdaQuery()
                .eq(PenaltyRecord::getUserId, userId)
                .eq(PenaltyRecord::getStatus, PenaltyStatusEnum.UNPAID.getCode()));
        if (unpaidPenalties != null && unpaidPenalties > 0) {
            throw new CustomException(ErrorCode.CONFLICT, "存在未支付的违约金，请先结清后再退卡");
        }

        Date now = new Date();
        // 原子注销：WHERE 带 status 条件，并发重复注销只会有一个请求成功
        int rows = libraryCardMapper.update(null, Wrappers.<LibraryCard>lambdaUpdate()
                .set(LibraryCard::getStatus, CardStatusEnum.CANCELLED.getCode())
                .set(LibraryCard::getCancelTime, now)
                .set(LibraryCard::getActiveUserId, null)
                .eq(LibraryCard::getUserId, userId)
                .eq(LibraryCard::getStatus, CardStatusEnum.NORMAL.getCode()));
        if (rows == 0) {
            throw new CustomException(ErrorCode.CONFLICT, "借书卡已注销或不存在");
        }

        // 退卡退钱：余额全额退回（演示环境无真实支付渠道，以退款流水表达"已退回原支付渠道"）
        Wallet wallet = walletService.getByUserId(userId);
        BigDecimal refundAmount = wallet != null && wallet.getBalance() != null
                ? wallet.getBalance() : BigDecimal.ZERO;
        if (refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletService.refundAll(userId, refundAmount, card.getCardNo());
        }
        return new CancelCardVO()
                .setCardNo(card.getCardNo())
                .setUserId(userId)
                .setStatus(CardStatusEnum.CANCELLED.getCode())
                .setStatusDesc(CardStatusEnum.CANCELLED.getDescription())
                .setCancelTime(now)
                .setRefundAmount(refundAmount);
    }

    /**
     * 查询当前用户的借书卡：未办卡返回 null 空视图（前端据此提示办卡）
     */
    @Override
    public LibraryCardVO getCard() {
        LibraryCard card = getActiveCard(UserContext.getUserId());
        return card != null ? toVO(card) : null;
    }

    /**
     * 查询用户正常状态的借书卡（借阅前置校验用，未办卡返回 null）
     */
    @Override
    public LibraryCard getActiveCard(Long userId) {
        // 只认正常状态卡（注销卡不算持有）
        return libraryCardMapper.selectOne(Wrappers.<LibraryCard>lambdaQuery()
                .eq(LibraryCard::getUserId, userId)
                .eq(LibraryCard::getStatus, CardStatusEnum.NORMAL.getCode()));
    }

    /**
     * 实体转出参 VO：补充状态描述
     */
    private LibraryCardVO toVO(LibraryCard card) {
        LibraryCardVO vo = new LibraryCardVO();
        BeanUtils.copyProperties(card, vo);
        CardStatusEnum statusEnum = CardStatusEnum.of(card.getStatus());
        vo.setStatusDesc(statusEnum != null ? statusEnum.getDescription() : "未知");
        return vo;
    }

    /**
     * 生成卡号：LC + 日期（8 位）+ 6 位随机数（card_no 唯一索引兜底）
     */
    private String generateCardNo() {
        return "LC" + DateUtil.format(new Date(), "yyyyMMdd") + RandomUtil.randomNumbers(6);
    }
}
