package com.library.application.service.impl;

import cn.hutool.core.date.DateUnit;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.model.enums.*;
import com.library.application.model.response.BookInternalVO;
import com.library.application.service.IBookService;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.entity.BorrowRecord;
import com.library.application.model.entity.LibraryUser;
import com.library.application.model.request.BorrowBookRequest;
import com.library.application.model.request.ReturnBookRequest;
import com.library.application.model.response.BorrowRecordVO;
import com.library.application.model.response.ReadContentVO;
import com.library.application.model.response.ReturnBookVO;
import com.library.application.service.IBorrowRecordService;
import com.library.application.support.UserContext;
import com.library.application.mapper.LibraryCardMapper;
import com.library.application.model.entity.LibraryCard;
import com.library.application.model.response.PenaltyRecordVO;
import com.library.application.service.IPenaltyRecordService;
import com.library.application.service.IWalletService;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.common.utils.StringUtils;
import com.library.infrastructure.web.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 借阅记录领域服务实现——本系统的核心业务逻辑所在（押金制 + 多身份识别）。
 *
 * <p><b>业务模型（见 DESIGN.md D17）</b>：
 * 1. 借阅不再强制办卡——借阅人身份三选一：登录 token / 身份证件 / 借书卡，
 *    自助柜台与管理员柜台均可凭"身份证件信息或借书卡信息"为读者办理（无需登录）；
 * 2. 借书支付由"借书费"改为"押金"：借阅时从钱包扣除押金（配置 library.payment.deposit-amount）；
 * 3. 还书结算：按时归还 → 全额退押金；逾期归还 → 逾期费优先从押金抵扣、
 *    剩余押金退回钱包、押金不足的部分挂账（违约金剩余待支付，pay 接口结清）。
 *
 * <p><b>并发防护（沿用既有模式）</b>：
 * - 超借：原子 UPDATE（WHERE available_copies > 0）保证库存永不为负；
 * - 重复借阅：唯一索引 uk_user_active 硬保证 + 应用层预检查友好提示；
 * - 钱包透支：原子 UPDATE（WHERE balance >= 金额）保证余额永不为负。
 *
 * @author AlexWang
 */
@Service
public class BorrowRecordServiceImpl extends ServiceImpl<BorrowRecordMapper, BorrowRecord>  implements IBorrowRecordService {

    private static final Logger log = LoggerFactory.getLogger(BorrowRecordServiceImpl.class);

    @Autowired
    private BorrowRecordMapper borrowRecordMapper;

    @Autowired
    private LibraryUserMapper libraryUserMapper;

    @Autowired
    private LibraryCardMapper libraryCardMapper;

    @Autowired
    private IBookService bookService;

    @Autowired
    private IWalletService walletService;

    @Autowired
    private IPenaltyRecordService penaltyService;

    /**
     * 借期天数（配置项 library.borrow.period-days，默认 14 天，假设 H3）
     */
    @Value("${library.borrow.period-days:14}")
    private int periodDays;

    /**
     * 逾期违约金日费率（元/天，配置项 library.payment.penalty-daily-rate，默认 1 元）
     */
    @Value("${library.payment.penalty-daily-rate:1.00}")
    private BigDecimal penaltyDailyRate;

    /**
     * 借书押金（元/本，配置项 library.payment.deposit-amount，默认 50 元）
     */
    @Value("${library.payment.deposit-amount:50.00}")
    private BigDecimal depositAmount;

    /**
     * 借阅图书（核心流程，押金制）。
     *
     * <p>步骤与失败处理（全部在同一本地事务内，任一步失败整体回滚）：
     * 1. 借阅人识别：优先请求体中的身份证件/借书卡信息（自助柜台/管理员），其次登录用户；
     * 2. 锁用户行（SELECT ... FOR UPDATE）：与退卡（cancel 同样先锁用户行）互斥，
     *    防止"退卡检查无借阅中 → 退款清零"窗口内并发借书的押金被退款冲销
     *    （退卡先提交则借书押金扣款因余额清零失败；借书先提交则退卡锁行后能看到新借阅记录被拒绝）；
     * 3. 违约金校验：存在未支付挂账先结清（先清欠、后借书）；
     * 4. 图书校验：存在、已上架（失败无副作用）；
     * 5. 重复借阅预检查（友好提示；并发最终防线是唯一索引 uk_user_active）；
     * 6. 原子扣库存 → 失败即"库存不足"（无副作用）；
     * 7. 原子扣押金 → 失败即"余额不足"（异常触发回滚，库存自动恢复）；
     * 8. 写借阅记录（押金状态=押金中；唯一索引冲突转译为重复借阅，回滚自动恢复库存与押金）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public BorrowRecordVO borrow(BorrowBookRequest request) {
        Long bookId = request.getBookId();

        // ---- 1. 借阅人识别（登录 token / 身份证件 / 借书卡，三选一，见 D17） ----
        LibraryUser user = resolveBorrower(request.getIdCardNo(), request.getIdCardName(), request.getCardNo());
        Long userId = user.getId();

        // ---- 2. 锁用户行：与退卡互斥（见类注释与 LibraryUserMapper.selectByIdForUpdate） ----
        LibraryUser lockedUser = libraryUserMapper.selectByIdForUpdate(userId);
        if (lockedUser == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "用户不存在，请检查系统数据");
        }
        user = lockedUser;

        // ---- 3. 违约金校验（挂账未结清前禁止再借，见 DESIGN.md D12） ----
        if (penaltyService.hasUnpaid(userId)) {
            throw new CustomException(ErrorCode.CONFLICT, "存在未支付的违约金，请先结清");
        }

        // ---- 4. 图书校验（进程内直接调用，业务异常原样传播） ----
        BookInternalVO book = bookService.getBookInternal(bookId);
        if (!BookStatusEnum.isOnShelf(book.getStatus())) {
            throw new CustomException(ErrorCode.CONFLICT, "图书已下架，无法借阅");
        }

        // ---- 5. 重复借阅预检查（并发场景的最终防线是唯一索引 uk_user_active） ----
        Long activeCount = borrowRecordMapper.selectCount(Wrappers.<BorrowRecord>lambdaQuery()
                .eq(BorrowRecord::getUserId, userId)
                .eq(BorrowRecord::getBookId, bookId)
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode()));
        if (activeCount != null && activeCount > 0) {
            throw new CustomException(ErrorCode.CONFLICT, "您已借阅该书，请先归还");
        }

        // ---- 6. 原子扣库存（失败无副作用，直接结束） ----
        if (!bookService.deductStock(bookId)) {
            throw new CustomException(ErrorCode.CONFLICT, "该书库存不足，无法借阅");
        }

        // ---- 7. 借书押金扣款（原子扣款，余额不足事务回滚、库存自动恢复） ----
        String borrowNo = generateBorrowNo();
        walletService.deduct(userId, depositAmount, PaymentTypeEnum.DEPOSIT, borrowNo);

        // ---- 8. 写借阅记录；唯一索引冲突 = 并发重复借阅，事务回滚自动恢复库存与押金 ----
        Date now = new Date();
        BorrowRecord record = new BorrowRecord()
                .setBorrowNo(borrowNo)
                .setUserId(userId)
                .setUserName(user.getName())
                .setBookId(bookId)
                .setBookTitle(book.getTitle())
                .setStatus(BorrowStatusEnum.BORROWED.getCode())
                .setBorrowTime(now)
                // 应还时间 = 借阅时间 + 借期天数
                .setDueTime(DateUtil.offsetDay(now, periodDays))
                .setDepositAmount(depositAmount)
                .setDepositStatus(BorrowDepositStatusEnum.HELD.getCode())
                .setActiveBookId(bookId);
        try {
            borrowRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 唯一索引拦截的并发冲突：按索引名精确转译为业务语义错误，事务回滚自动恢复库存与押金
            if (isIndexConflict(e, "uk_user_active")) {
                // 并发重复借阅（唯一索引 uk_user_active 兜底）
                log.warn("重复借阅被唯一索引拦截，事务回滚自动恢复库存与押金。userId={}, bookId={}", userId, bookId);
                throw new CustomException(ErrorCode.CONFLICT, "您已借阅该书，请先归还");
            }
            // 借阅流水号撞号（时间戳+随机数，概率约每毫秒万分之一，uk_borrow_no 兜底）
            log.error("借阅流水号唯一索引冲突，事务回滚。borrowNo={}", borrowNo, e);
            throw new CustomException(ErrorCode.CONFLICT, "系统繁忙，请稍后重试");
        }
        return toVO(record);
    }

    /**
     * 归还图书（押金制：按时退押金、逾期押金抵扣 + 差额退还 + 不足挂账）。
     *
     * <p>幂等设计（不变量 I3）：带 status 条件的原子 UPDATE——
     * 已归还的记录再次归还时影响 0 行，返回"已归还"而非重复结算资金。
     *
     * <p>押金结算（见 DESIGN.md D17）：
     * 按时归还 → 押金全额退回钱包；
     * 逾期归还 → 逾期费 = 逾期天数 × 日费率，押金先抵扣（offset = min(押金,逾期费)），
     * 剩余押金退回钱包；押金不足抵扣的部分由违约金服务尝试钱包扣款、余额不足挂账。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReturnBookVO returnBook(ReturnBookRequest request) {
        BorrowRecord record = borrowRecordMapper.selectById(request.getBorrowId());
        if (record == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "借阅记录不存在");
        }
        // ---- 操作者识别 + 归属校验（自助柜台/管理员凭身份证或借书卡为读者办理） ----
        LibraryUser operator = resolveBorrower(request.getIdCardNo(), request.getIdCardName(), request.getCardNo());
        if (!record.getUserId().equals(operator.getId())) {
            throw new CustomException(ErrorCode.FORBIDDEN, "操作者与借阅记录归属不一致，无法办理归还");
        }
        if (!BorrowStatusEnum.isBorrowed(record.getStatus())) {
            throw new CustomException(ErrorCode.CONFLICT, "该借阅已归还，请勿重复操作");
        }

        Date now = new Date();
        // 原子更新：WHERE 带 status 条件，并发重复归还只会有一个请求成功；
        // 押金在归还时刻必然一次性结清（退还/抵扣），故押金状态一并置为"已结清"
        int rows = borrowRecordMapper.update(null, Wrappers.<BorrowRecord>lambdaUpdate()
                .set(BorrowRecord::getStatus, BorrowStatusEnum.RETURNED.getCode())
                .set(BorrowRecord::getReturnTime, now)
                .set(BorrowRecord::getDepositStatus, BorrowDepositStatusEnum.SETTLED.getCode())
                .set(BorrowRecord::getActiveBookId, null)
                .eq(BorrowRecord::getId, request.getBorrowId())
                .eq(BorrowRecord::getUserId, record.getUserId())
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode()));
        if (rows == 0) {
            throw new CustomException(ErrorCode.CONFLICT, "该借阅已归还，请勿重复操作");
        }

        // 回补库存（同库同事务，失败即整体回滚）；
        // 正常流程不会失败（借出中必有可用容量缺口）；仅当管理员异常调小总副本数等边界场景下
        // available >= total 时不回补——记 WARN 留痕，归还照常成功（幂等状态更新已完成）
        if (!bookService.restoreStock(record.getBookId())) {
            log.warn("归还时库存回补未生效（available_copies 已达 total_copies 上限）。borrowId={}, bookId={}",
                    record.getId(), record.getBookId());
        }

        // ---- 押金与违约金结算（核心） ----
        BigDecimal deposit = record.getDepositAmount() != null
                ? record.getDepositAmount() : BigDecimal.ZERO;
        BigDecimal refund = deposit;
        PenaltyRecordVO penalty = null;
        // 逾期：计算逾期费 = 逾期天数 × 日费率，押金优先抵扣、差额退还、不足挂账
        if (record.getDueTime() != null && now.after(record.getDueTime())) {
            int overdueDays = calcOverdueDays(record.getDueTime(), now);
            BigDecimal fee = penaltyDailyRate.multiply(BigDecimal.valueOf(overdueDays));
            // 逾期费优先从押金抵扣（担保作用，见 D17），剩余押金退回
            BigDecimal offset = deposit.min(fee);
            refund = deposit.subtract(offset);
            penalty = penaltyService.createAndSettle(record.getId(), record.getUserId(),
                    record.getBookId(), record.getBookTitle(), overdueDays, fee, offset);
        }
        // 剩余押金退回钱包（按时归还=全额，逾期=押金抵扣后的差额）
        if (refund.compareTo(BigDecimal.ZERO) > 0) {
            walletService.refund(record.getUserId(), refund, PaymentTypeEnum.DEPOSIT_REFUND, record.getBorrowNo());
        }

        record.setStatus(BorrowStatusEnum.RETURNED.getCode());
        record.setReturnTime(now);
        record.setDepositStatus(BorrowDepositStatusEnum.SETTLED.getCode());
        record.setActiveBookId(null);
        return new ReturnBookVO()
                .setBorrow(toVO(record))
                .setPenalty(penalty)
                .setDepositRefund(refund);
    }

    /**
     * 查看当前借阅（登录用户借阅中的图书，按借阅时间倒序；需登录）
     */
    @Override
    public List<BorrowRecordVO> listCurrent() {
        Long userId = UserContext.getUserId();
        // 只查借阅中记录，按借阅时间倒序
        List<BorrowRecord> records = borrowRecordMapper.selectList(Wrappers.<BorrowRecord>lambdaQuery()
                .eq(BorrowRecord::getUserId, userId)
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode())
                .orderByDesc(BorrowRecord::getBorrowTime));
        return records.stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 在线阅读：校验"借阅中 + 本人"后返回数字内容地址（内容授权边界，见 DESIGN.md 5.2；需登录）。
     *
     * <p><b>并发控制（SELECT ... FOR UPDATE 行级锁，见 BorrowRecordMapper.selectByIdForUpdate）</b>：
     * 锁行读与归还的带 status 条件 UPDATE 同行走锁互斥——归还先提交则此处锁行后
     * 读到"已归还"（409 阅读授权终止），关闭"校验通过后瞬间被归还"的竞态窗口；
     * 校验通过则说明校验时刻记录确为"借阅中"。
     * 数字内容地址为一次性授权，拿到地址后发生的归还仍以内容服务器最终校验为准（见 DESIGN.md 5.2）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReadContentVO read(Long borrowId) {
        // 锁行读（必须在事务内）：与并发归还互斥，读到的是最新提交状态
        BorrowRecord record = borrowRecordMapper.selectByIdForUpdate(borrowId);
        if (record == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "借阅记录不存在");
        }
        if (!UserContext.getUserId().equals(record.getUserId())) {
            throw new CustomException(ErrorCode.FORBIDDEN, "无权操作他人的借阅记录");
        }
        if (!BorrowStatusEnum.isBorrowed(record.getStatus())) {
            throw new CustomException(ErrorCode.CONFLICT, "该借阅已归还，阅读授权已终止");
        }
        BookInternalVO book = bookService.getBookInternal(record.getBookId());
        // 内容地址为空视为数字资源缺失
        if (StringUtils.isBlank(book.getContentUrl())) {
            throw new CustomException(ErrorCode.NOT_FOUND, "数字内容资源不存在");
        }
        return new ReadContentVO(borrowId, record.getBookId(), record.getBookTitle(), book.getContentUrl());
    }

    /**
     * 借阅人/操作者识别（见 DESIGN.md D17）：
     * 1. 身份证件信息优先（自助柜台/管理员为读者办理）——身份证号匹配系统登记信息，
     *    姓名可选配对校验（防证件号误输）；
     * 2. 其次借书卡号（凭卡识别持卡人）；
     * 3. 最后登录用户（X-User token，由拦截器写入 UserContext）；
     * 三者皆无 → 401"请先登录，或提供身份证件/借书卡信息"。
     */
    private LibraryUser resolveBorrower(String idCardNo, String idCardName, String cardNo) {
        // ---- 1. 身份证件识别 ----
        if (StringUtils.isNotBlank(idCardNo)) {
            LibraryUser user = libraryUserMapper.selectOne(Wrappers.<LibraryUser>lambdaQuery()
                    .eq(LibraryUser::getIdNo, idCardNo));
            if (user == null) {
                throw new CustomException(ErrorCode.NOT_FOUND, "该身份证件未在系统登记，请先办理用户登记与充值");
            }
            if (StringUtils.isNotBlank(idCardName) && !user.getName().equals(idCardName)) {
                throw new CustomException(ErrorCode.FORBIDDEN, "身份证件与姓名不匹配，请核对后重试");
            }
            return user;
        }
        // ---- 2. 借书卡识别 ----
        if (StringUtils.isNotBlank(cardNo)) {
            LibraryCard card = libraryCardMapper.selectOne(Wrappers.<LibraryCard>lambdaQuery()
                    .eq(LibraryCard::getCardNo, cardNo)
                    .eq(LibraryCard::getStatus, CardStatusEnum.NORMAL.getCode()));
            if (card == null) {
                throw new CustomException(ErrorCode.NOT_FOUND, "借书卡不存在或已注销");
            }
            LibraryUser user = libraryUserMapper.selectById(card.getUserId());
            if (user == null) {
                throw new CustomException(ErrorCode.NOT_FOUND, "借书卡持有人不存在，请检查系统数据");
            }
            return user;
        }
        // ---- 3. 登录用户 ----
        Long tokenUserId = UserContext.getUserId();
        if (tokenUserId != null) {
            LibraryUser user = libraryUserMapper.selectById(tokenUserId);
            if (user == null) {
                throw new CustomException(ErrorCode.NOT_FOUND, "用户不存在，请检查登录状态");
            }
            return user;
        }
        throw new CustomException(ErrorCode.UNAUTHORIZED, "请先登录，或提供身份证件/借书卡信息");
    }

    /**
     * 实体转出参 VO：补充状态描述、押金状态描述与逾期计算属性
     *
     * <p>逾期 = 借阅中 && 当前时间已过应还时间（计算属性，不落库，见 DESIGN.md D7）；
     * 逾期天数/预计违约金供"查看已借书籍"提前告知读者欠费风险，
     * 实际金额以归还时刻结算为准（见 D12/D17）。
     */
    private BorrowRecordVO toVO(BorrowRecord record) {
        BorrowRecordVO vo = new BorrowRecordVO();
        BeanUtils.copyProperties(record, vo);
        BorrowStatusEnum statusEnum = BorrowStatusEnum.of(record.getStatus());
        vo.setStatusDesc(statusEnum != null ? statusEnum.getDescription() : "未知");
        BorrowDepositStatusEnum depositEnum = BorrowDepositStatusEnum.of(record.getDepositStatus());
        vo.setDepositStatusDesc(depositEnum != null ? depositEnum.getDescription() : "未知");
        // 逾期为计算属性（借阅中 && 已过应还时间），不落库，归还时刻才实际结算
        boolean overdue = BorrowStatusEnum.isBorrowed(record.getStatus())
                && record.getDueTime() != null
                && new Date().after(record.getDueTime());
        vo.setOverdue(overdue);
        if (overdue) {
            int overdueDays = calcOverdueDays(record.getDueTime(), new Date());
            vo.setOverdueDays(overdueDays);
            vo.setPenaltyAmount(penaltyDailyRate.multiply(BigDecimal.valueOf(overdueDays)));
        }
        return vo;
    }

    /**
     * 计算逾期天数：应还时间到归还时间的小时数向上取整到天，不足 1 天按 1 天计
     * （逾期即产生违约金，最小计量单位为 1 天，见 DESIGN.md D12）。
     */
    private int calcOverdueDays(Date dueTime, Date returnTime) {
        long hours = DateUtil.between(dueTime, returnTime, DateUnit.HOUR);
        // 小时数向上取整到天，最少按 1 天计
        return (int) Math.max(1, (hours + 23) / 24);
    }

    /**
     * 生成借阅流水号：BR + 时间戳（毫秒）+ 4 位随机数。
     * 冲突概率可忽略（约每毫秒万分之一），borrow_no 唯一索引兜底。
     */
    private String generateBorrowNo() {
        return "BR" + DateUtil.format(new Date(), "yyyyMMddHHmmssSSS") + RandomUtil.randomNumbers(4);
    }

    /**
     * 判断唯一索引冲突是否命中指定索引（MySQL DuplicateKeyException 消息包含索引名，
     * 据此把数据库层的并发兜底精确转译为业务语义，避免误报）。
     */
    private boolean isIndexConflict(DuplicateKeyException e, String indexName) {
        return e.getMessage() != null && e.getMessage().contains(indexName);
    }
}
