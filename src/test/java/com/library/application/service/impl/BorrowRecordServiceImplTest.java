package com.library.application.service.impl;

import cn.hutool.core.date.DateUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.library.application.model.enums.BookStatusEnum;
import com.library.application.model.response.BookInternalVO;
import com.library.application.service.IBookService;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.entity.BorrowRecord;
import com.library.application.model.entity.LibraryUser;
import com.library.application.model.enums.BorrowDepositStatusEnum;
import com.library.application.model.enums.BorrowStatusEnum;
import com.library.application.model.request.BorrowBookRequest;
import com.library.application.model.request.ReturnBookRequest;
import com.library.application.model.response.BorrowRecordVO;
import com.library.application.model.response.ReadContentVO;
import com.library.application.model.response.ReturnBookVO;
import com.library.application.support.UserContext;
import com.library.application.mapper.LibraryCardMapper;
import com.library.application.model.entity.LibraryCard;
import com.library.application.model.enums.CardStatusEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.response.PenaltyRecordVO;
import com.library.application.service.IPenaltyRecordService;
import com.library.application.service.IWalletService;
import com.library.application.service.impl.BorrowRecordServiceImpl;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.web.exception.ErrorCode;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 借阅服务核心逻辑单元测试（押金制 + 多身份识别版）。
 *
 * <p>测试策略（见 DESIGN.md 7.3）：纯 Mockito，不依赖 Spring 容器与外部中间件。
 * 覆盖关键业务路径：借阅成功（扣押金）/ 库存不足 / 重复借阅 / 违约金挂账拦截 /
 * 余额不足 / 身份证识别借阅（自助柜台）/ 证号与姓名不匹配 / 无身份拒绝 /
 * 按时归还退押金 / 逾期归还押金足额抵扣 / 逾期归还押金不足抵扣 /
 * 重复归还 / 已借列表逾期信息 / 已借列表无逾期 /
 * 在线阅读锁行校验（成功 / 并发归还交错 409 / 越权 403 / 内容缺失 404）。
 *
 * <p>变化：移除借书卡前置校验（ICardService 不再参与借阅），
 * 新增 LibraryCardMapper（凭卡识别）与 IWalletService 押金结算协作。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class BorrowRecordServiceImplTest {

    @Mock
    private BorrowRecordMapper borrowRecordMapper;

    @Mock
    private LibraryUserMapper libraryUserMapper;

    @Mock
    private LibraryCardMapper libraryCardMapper;

    @Mock
    private IBookService bookService;

    @Mock
    private IWalletService walletService;

    @Mock
    private IPenaltyRecordService penaltyService;

    @InjectMocks
    private BorrowRecordServiceImpl service;

    private static final Long USER_ID = 1001L;
    private static final Long BOOK_ID = 1L;
    private static final BigDecimal DEPOSIT = new BigDecimal("50.00");
    private static final String ID_CARD_NO = "110101199001011234";

    @BeforeAll
    static void initMybatisPlus() {
        // 纯单元测试不经过 Spring 容器，MyBatis-Plus 的实体元信息（lambda 列映射缓存）
        // 需要手工装载，否则 Wrappers.lambdaQuery/lambdaUpdate 无法解析列名
        // （生产环境由 MP 启动流程自动完成此初始化）
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), BorrowRecord.class);
    }

    @BeforeEach
    void setUp() {
        // 模拟拦截器行为：写入当前请求用户上下文（自助柜台测试用例中会 clear）
        UserContext.set(USER_ID);
        // @Value 字段依赖 Spring 容器注入，单元测试环境手工注入业务配置
        ReflectionTestUtils.setField(service, "periodDays", 14);
        ReflectionTestUtils.setField(service, "penaltyDailyRate", new BigDecimal("1.00"));
        ReflectionTestUtils.setField(service, "depositAmount", DEPOSIT);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    /**
     * 构造上架图书的内部视图
     */
    private BookInternalVO mockBook() {
        return new BookInternalVO()
                .setId(BOOK_ID)
                .setTitle("Java 编程思想")
                .setStatus(BookStatusEnum.ON_SHELF.getCode())
                .setContentUrl("https://example.com/ebooks/1.pdf");
    }

    /**
     * 构造借阅用户
     */
    private LibraryUser mockUser() {
        return new LibraryUser().setId(USER_ID).setName("张小明").setIdNo(ID_CARD_NO);
    }

    /**
     * 基础前置（登录用户借书）：识别用户、锁用户行、无挂账、图书存在、无重复借阅、库存充足
     */
    private void stubCommonBorrowPreconditions() {
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(penaltyService.hasUnpaid(USER_ID)).thenReturn(false);
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook());
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookService.deductStock(BOOK_ID)).thenReturn(true);
    }

    /**
     * 构造借阅中的记录
     */
    private BorrowRecord mockBorrowedRecord() {
        return new BorrowRecord()
                .setId(10L)
                .setBorrowNo("BR2026091600010001")
                .setUserId(USER_ID)
                .setUserName("张小明")
                .setBookId(BOOK_ID)
                .setBookTitle("Java 编程思想")
                .setStatus(BorrowStatusEnum.BORROWED.getCode())
                .setBorrowTime(DateUtil.offsetDay(new Date(), -3))
                .setDueTime(DateUtil.offsetDay(new Date(), 11))
                .setDepositAmount(DEPOSIT)
                .setDepositStatus(BorrowDepositStatusEnum.HELD.getCode())
                .setActiveBookId(BOOK_ID);
    }

    @Test
    @DisplayName("借阅成功：扣押金 + 扣库存 + 生成借阅记录，押金状态=押金中")
    void borrowSuccess() {
        // given
        stubCommonBorrowPreconditions();
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenReturn(new BigDecimal("130.00"));
        when(borrowRecordMapper.insert(any(BorrowRecord.class))).thenAnswer(invocation -> {
            BorrowRecord record = invocation.getArgument(0);
            record.setId(1L);
            return 1;
        });

        // when
        BorrowRecordVO vo = service.borrow(new BorrowBookRequest().setBookId(BOOK_ID));

        // then：记录字段完整、押金 50 元状态"押金中"、借期为默认 14 天
        assertNotNull(vo);
        assertEquals(USER_ID, vo.getUserId());
        assertEquals("张小明", vo.getUserName());
        assertEquals(BorrowStatusEnum.BORROWED.getCode(), vo.getStatus());
        assertEquals(0, DEPOSIT.compareTo(vo.getDepositAmount()));
        assertEquals(BorrowDepositStatusEnum.HELD.getCode(), vo.getDepositStatus());
        assertTrue(vo.getBorrowNo().startsWith("BR"));
        assertNotNull(vo.getDueTime());
        assertTrue(vo.getDueTime().after(vo.getBorrowTime()));
        verify(bookService).deductStock(BOOK_ID);
        verify(walletService).deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString());
    }

    @Test
    @DisplayName("库存不足：抛出冲突异常（409），不扣押金、不写入借阅记录")
    void borrowWhenNoStock() {
        stubCommonBorrowPreconditions();
        // 原子扣减返回 false = 无库存
        when(bookService.deductStock(BOOK_ID)).thenReturn(false);

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
        verify(borrowRecordMapper, never()).insert(any());
    }

    @Test
    @DisplayName("重复借阅：预检查拦截（409），不扣库存、不扣押金")
    void borrowWhenAlreadyBorrowed() {
        // 只桩重复检查前的步骤（严格桩检测：后续不会被触达的 deductStock 不能打桩）
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(penaltyService.hasUnpaid(USER_ID)).thenReturn(false);
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook());
        // 存在借阅中的记录
        when(borrowRecordMapper.selectCount(any())).thenReturn(1L);

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(bookService, never()).deductStock(anyLong());
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("并发重复借阅：预检查双双通过后由唯一索引 uk_user_active 兜底拦截（409），事务回滚恢复库存与押金")
    void borrowConcurrentDuplicateByUniqueIndex() {
        // given：预检查通过（0 条），插入时另一并发请求已占用（唯一索引冲突）
        stubCommonBorrowPreconditions();
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenReturn(new BigDecimal("130.00"));
        when(borrowRecordMapper.insert(any(BorrowRecord.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry '1001-1' for key 'borrow_record.uk_user_active'"));

        // when
        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        // then：转译为重复借阅语义 409（生产环境事务回滚自动恢复库存与押金）
        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        assertEquals("您已借阅该书，请先归还", ex.getMessage());
    }

    @Test
    @DisplayName("借阅流水号撞号：唯一索引 uk_borrow_no 兜底转译（409），不误报为重复借阅")
    void borrowWhenBorrowNoConflict() {
        // given：借阅流水号撞号（时间戳+随机数冲突，概率极低，唯一索引兜底）
        stubCommonBorrowPreconditions();
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenReturn(new BigDecimal("130.00"));
        when(borrowRecordMapper.insert(any(BorrowRecord.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'BR2026091600010001' for key 'borrow_record.uk_borrow_no'"));

        // when
        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        // then：按索引名精确转译，避免把流水号冲突误报为"重复借阅"
        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        assertEquals("系统繁忙，请稍后重试", ex.getMessage());
    }

    @Test
    @DisplayName("存在未支付违约金：先清欠后借书（409）")
    void borrowWithUnpaidPenalty() {
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(penaltyService.hasUnpaid(USER_ID)).thenReturn(true);

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(bookService, never()).deductStock(anyLong());
    }

    @Test
    @DisplayName("钱包余额不足（押金扣款失败）：异常传播（409），不写入借阅记录")
    void borrowWhenWalletInsufficient() {
        stubCommonBorrowPreconditions();
        // 押金原子扣款失败 → 余额不足（生产环境事务回滚自动恢复库存，此处验证异常传播）
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenThrow(new CustomException(ErrorCode.CONFLICT, "钱包余额不足，请先充值"));

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(borrowRecordMapper, never()).insert(any());
    }

    @Test
    @DisplayName("自助柜台凭身份证借书：无需登录，按证号识别借阅人")
    void borrowByIdCard() {
        // given：无登录用户（自助机），凭身份证识别
        UserContext.clear();
        when(libraryUserMapper.selectOne(any())).thenReturn(mockUser());
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(penaltyService.hasUnpaid(USER_ID)).thenReturn(false);
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook());
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookService.deductStock(BOOK_ID)).thenReturn(true);
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenReturn(new BigDecimal("130.00"));
        when(borrowRecordMapper.insert(any(BorrowRecord.class))).thenAnswer(invocation -> {
            invocation.<BorrowRecord>getArgument(0).setId(1L);
            return 1;
        });

        // when：身份证件信息在请求体中（自助柜台/管理员录入）
        BorrowRecordVO vo = service.borrow(new BorrowBookRequest()
                .setBookId(BOOK_ID)
                .setIdCardNo(ID_CARD_NO)
                .setIdCardName("张小明"));

        // then：借阅记录归属识别出的用户
        assertEquals(USER_ID, vo.getUserId());
        assertEquals("张小明", vo.getUserName());
    }

    @Test
    @DisplayName("身份证件与姓名不匹配：拒绝办理（403）")
    void borrowByIdCardNameMismatch() {
        UserContext.clear();
        when(libraryUserMapper.selectOne(any())).thenReturn(mockUser());

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest()
                        .setBookId(BOOK_ID)
                        .setIdCardNo(ID_CARD_NO)
                        .setIdCardName("李小红")));

        assertEquals(ErrorCode.FORBIDDEN.getCode(), ex.getCode());
        verify(bookService, never()).deductStock(anyLong());
    }

    @Test
    @DisplayName("借书卡识别：凭卡号识别持卡人借书")
    void borrowByCardNo() {
        UserContext.clear();
        when(libraryCardMapper.selectOne(any())).thenReturn(new LibraryCard()
                .setCardNo("LC20260901000001").setUserId(USER_ID)
                .setStatus(CardStatusEnum.NORMAL.getCode()));
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(penaltyService.hasUnpaid(USER_ID)).thenReturn(false);
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook());
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookService.deductStock(BOOK_ID)).thenReturn(true);
        when(walletService.deduct(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT), anyString()))
                .thenReturn(new BigDecimal("130.00"));
        when(borrowRecordMapper.insert(any(BorrowRecord.class))).thenAnswer(invocation -> {
            invocation.<BorrowRecord>getArgument(0).setId(1L);
            return 1;
        });

        // when
        BorrowRecordVO vo = service.borrow(new BorrowBookRequest()
                .setBookId(BOOK_ID)
                .setCardNo("LC20260901000001"));

        // then
        assertEquals(USER_ID, vo.getUserId());
    }

    @Test
    @DisplayName("无登录且无证件信息：拒绝办理（401）")
    void borrowWithoutIdentity() {
        UserContext.clear();

        CustomException ex = assertThrows(CustomException.class,
                () -> service.borrow(new BorrowBookRequest().setBookId(BOOK_ID)));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
        verify(bookService, never()).deductStock(anyLong());
    }

    @Test
    @DisplayName("按时归还：全额退押金（50 元），无违约金")
    void returnBookOnTime() {
        // given：未逾期记录，归属校验通过，原子更新影响 1 行
        BorrowRecord record = mockBorrowedRecord();
        when(borrowRecordMapper.selectById(10L)).thenReturn(record);
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(borrowRecordMapper.update(any(), any())).thenReturn(1);
        when(bookService.restoreStock(BOOK_ID)).thenReturn(true);
        when(walletService.refund(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT_REFUND), anyString()))
                .thenReturn(new BigDecimal("230.00"));

        // when
        ReturnBookVO result = service.returnBook(new ReturnBookRequest().setBorrowId(10L));

        // then：押金全额退还、无违约金、押金状态已结清
        assertEquals(BorrowStatusEnum.RETURNED.getCode(), result.getBorrow().getStatus());
        assertEquals(BorrowDepositStatusEnum.SETTLED.getCode(), result.getBorrow().getDepositStatus());
        assertEquals(0, DEPOSIT.compareTo(result.getDepositRefund()));
        assertNull(result.getPenalty());
        verify(bookService).restoreStock(BOOK_ID);
        verify(walletService).refund(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT_REFUND), anyString());
        verify(penaltyService, never()).createAndSettle(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("逾期归还且押金足额：逾期费从押金抵扣，差额 48 元退还")
    void returnBookOverdueDepositCovers() {
        // given：应还时间在 2 天前 → 逾期费 2 元；押金 50 → 抵扣 2、退还 48
        BorrowRecord record = mockBorrowedRecord()
                .setBorrowTime(DateUtil.offsetDay(new Date(), -16))
                .setDueTime(DateUtil.offsetDay(new Date(), -2));
        when(borrowRecordMapper.selectById(10L)).thenReturn(record);
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(borrowRecordMapper.update(any(), any())).thenReturn(1);
        when(bookService.restoreStock(BOOK_ID)).thenReturn(true);
        when(penaltyService.createAndSettle(eq(10L), eq(USER_ID), eq(BOOK_ID), anyString(), anyInt(), any(), any()))
                .thenReturn(new PenaltyRecordVO().setId(1L).setPenaltyNo("PE2026091900010001")
                        .setOverdueDays(2).setAmount(new BigDecimal("2.00"))
                        .setPaidAmount(new BigDecimal("2.00")).setStatus(2));
        when(walletService.refund(eq(USER_ID), any(BigDecimal.class), eq(PaymentTypeEnum.DEPOSIT_REFUND), anyString()))
                .thenReturn(new BigDecimal("228.00"));

        // when
        ReturnBookVO result = service.returnBook(new ReturnBookRequest().setBorrowId(10L));

        // then：退还押金 = 50 − 2 = 48，违约金已结清
        assertNotNull(result.getPenalty());
        assertEquals(0, new BigDecimal("48.00").compareTo(result.getDepositRefund()));
        ArgumentCaptor<BigDecimal> amountCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        ArgumentCaptor<BigDecimal> offsetCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(penaltyService).createAndSettle(eq(10L), eq(USER_ID), eq(BOOK_ID), anyString(), anyInt(),
                amountCaptor.capture(), offsetCaptor.capture());
        assertEquals(0, new BigDecimal("2.00").compareTo(amountCaptor.getValue()));
        assertEquals(0, new BigDecimal("2.00").compareTo(offsetCaptor.getValue()));
        verify(walletService).refund(eq(USER_ID), eq(new BigDecimal("48.00")),
                eq(PaymentTypeEnum.DEPOSIT_REFUND), anyString());
    }

    @Test
    @DisplayName("逾期归还且押金不足抵扣：押金 50 全部抵扣、不退还，剩余 10 元挂账")
    void returnBookOverdueDepositInsufficient() {
        // given：应还时间在 60 天前 → 逾期费 60 元 > 押金 50 → 全额抵扣、退还 0
        BorrowRecord record = mockBorrowedRecord()
                .setBorrowTime(DateUtil.offsetDay(new Date(), -74))
                .setDueTime(DateUtil.offsetDay(new Date(), -60));
        when(borrowRecordMapper.selectById(10L)).thenReturn(record);
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());
        when(borrowRecordMapper.update(any(), any())).thenReturn(1);
        when(bookService.restoreStock(BOOK_ID)).thenReturn(true);
        when(penaltyService.createAndSettle(eq(10L), eq(USER_ID), eq(BOOK_ID), anyString(), anyInt(), any(), any()))
                .thenReturn(new PenaltyRecordVO().setId(1L).setPenaltyNo("PE2026091900010001")
                        .setOverdueDays(60).setAmount(new BigDecimal("60.00"))
                        .setPaidAmount(new BigDecimal("50.00"))
                        .setRemainingAmount(new BigDecimal("10.00")).setStatus(1));

        // when
        ReturnBookVO result = service.returnBook(new ReturnBookRequest().setBorrowId(10L));

        // then：押金全额抵扣（退还 0），违约金剩余 10 元挂账
        assertNotNull(result.getPenalty());
        assertEquals(0, BigDecimal.ZERO.compareTo(result.getDepositRefund()));
        verify(walletService, never()).refund(anyLong(), any(), any(), anyString());
        ArgumentCaptor<BigDecimal> offsetCaptor = ArgumentCaptor.forClass(BigDecimal.class);
        verify(penaltyService).createAndSettle(eq(10L), eq(USER_ID), eq(BOOK_ID), anyString(), anyInt(),
                any(), offsetCaptor.capture());
        assertEquals(0, new BigDecimal("50.00").compareTo(offsetCaptor.getValue()));
    }

    @Test
    @DisplayName("管理员凭身份证为读者办理归还：归属一致则通过")
    void returnBookByIdCard() {
        // given：管理员登录态下，请求体携带读者的身份证信息 → 识别为读者本人
        when(borrowRecordMapper.selectById(10L)).thenReturn(mockBorrowedRecord());
        when(libraryUserMapper.selectOne(any())).thenReturn(mockUser());
        when(borrowRecordMapper.update(any(), any())).thenReturn(1);
        when(bookService.restoreStock(BOOK_ID)).thenReturn(true);
        when(walletService.refund(eq(USER_ID), eq(DEPOSIT), eq(PaymentTypeEnum.DEPOSIT_REFUND), anyString()))
                .thenReturn(new BigDecimal("230.00"));

        // when
        ReturnBookVO result = service.returnBook(new ReturnBookRequest()
                .setBorrowId(10L)
                .setIdCardNo(ID_CARD_NO)
                .setIdCardName("张小明"));

        // then
        assertEquals(BorrowStatusEnum.RETURNED.getCode(), result.getBorrow().getStatus());
        assertEquals(0, DEPOSIT.compareTo(result.getDepositRefund()));
    }

    @Test
    @DisplayName("操作者与借阅记录归属不一致：拒绝办理归还（403）")
    void returnBookOwnerMismatch() {
        // given：身份证识别出的用户与借阅记录归属不同
        when(borrowRecordMapper.selectById(10L)).thenReturn(mockBorrowedRecord());
        when(libraryUserMapper.selectOne(any()))
                .thenReturn(new LibraryUser().setId(9999L).setName("别人").setIdNo("110101199202022345"));

        CustomException ex = assertThrows(CustomException.class,
                () -> service.returnBook(new ReturnBookRequest()
                        .setBorrowId(10L)
                        .setIdCardNo("110101199202022345")));

        assertEquals(ErrorCode.FORBIDDEN.getCode(), ex.getCode());
        verify(borrowRecordMapper, never()).update(any(), any());
        verify(bookService, never()).restoreStock(anyLong());
    }

    @Test
    @DisplayName("重复归还：幂等拦截（409），不重复结算资金")
    void returnBookTwice() {
        // given：已归还的记录
        BorrowRecord record = mockBorrowedRecord()
                .setStatus(BorrowStatusEnum.RETURNED.getCode())
                .setReturnTime(DateUtil.offsetDay(new Date(), -6))
                .setDepositStatus(BorrowDepositStatusEnum.SETTLED.getCode())
                .setActiveBookId(null);
        when(borrowRecordMapper.selectById(10L)).thenReturn(record);
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(mockUser());

        CustomException ex = assertThrows(CustomException.class,
                () -> service.returnBook(new ReturnBookRequest().setBorrowId(10L)));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(borrowRecordMapper, never()).update(any(), any());
        verify(bookService, never()).restoreStock(anyLong());
        verify(walletService, never()).refund(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("查看已借书籍：逾期记录展示逾期天数与预计违约金（押金制）")
    void listCurrentShowsOverdueInfo() {
        // given：借阅中且应还时间在 2 天前 → 逾期 2 天 × 1 元/天 = 2 元
        BorrowRecord record = mockBorrowedRecord()
                .setBorrowTime(DateUtil.offsetDay(new Date(), -16))
                .setDueTime(DateUtil.offsetDay(new Date(), -2));
        when(borrowRecordMapper.selectList(any())).thenReturn(java.util.Collections.singletonList(record));

        // when
        java.util.List<BorrowRecordVO> list = service.listCurrent();

        // then：逾期标记 + 逾期天数 + 预计违约金齐全
        assertEquals(1, list.size());
        BorrowRecordVO vo = list.get(0);
        assertEquals(Boolean.TRUE, vo.getOverdue());
        assertEquals(2, vo.getOverdueDays());
        assertEquals(0, new BigDecimal("2.00").compareTo(vo.getPenaltyAmount()));
    }

    @Test
    @DisplayName("查看已借书籍：未逾期记录不携带违约金信息")
    void listCurrentOnTimeShowsNoPenalty() {
        when(borrowRecordMapper.selectList(any()))
                .thenReturn(java.util.Collections.singletonList(mockBorrowedRecord()));

        // when
        java.util.List<BorrowRecordVO> list = service.listCurrent();

        // then
        assertEquals(Boolean.FALSE, list.get(0).getOverdue());
        assertNull(list.get(0).getOverdueDays());
        assertNull(list.get(0).getPenaltyAmount());
    }

    @Test
    @DisplayName("在线阅读：锁行读校验借阅中+本人通过后返回内容地址")
    void readSuccess() {
        // given：借阅中记录归属当前用户，图书存在且配置了内容地址
        when(borrowRecordMapper.selectByIdForUpdate(10L)).thenReturn(mockBorrowedRecord());
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook());

        // when
        ReadContentVO vo = service.read(10L);

        // then：返回借阅编号、图书编号与内容地址
        assertEquals(10L, vo.getBorrowId());
        assertEquals(BOOK_ID, vo.getBookId());
        assertEquals("https://example.com/ebooks/1.pdf", vo.getContentUrl());
    }

    @Test
    @DisplayName("在线阅读与并发归还交错：锁行读到已归还状态时拒绝（409，阅读授权终止）")
    void readWhenReturnedConcurrently() {
        // given：并发归还已提交——锁行读返回已归还记录
        when(borrowRecordMapper.selectByIdForUpdate(10L)).thenReturn(mockBorrowedRecord()
                .setStatus(BorrowStatusEnum.RETURNED.getCode())
                .setActiveBookId(null));

        // when
        CustomException ex = assertThrows(CustomException.class, () -> service.read(10L));

        // then：不再返回内容地址
        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(bookService, never()).getBookInternal(anyLong());
    }

    @Test
    @DisplayName("在线阅读他人记录：越权拦截（403）")
    void readOthersRecord() {
        // given：记录归属其他用户
        when(borrowRecordMapper.selectByIdForUpdate(10L)).thenReturn(mockBorrowedRecord().setUserId(9999L));

        // when
        CustomException ex = assertThrows(CustomException.class, () -> service.read(10L));

        // then
        assertEquals(ErrorCode.FORBIDDEN.getCode(), ex.getCode());
        verify(bookService, never()).getBookInternal(anyLong());
    }

    @Test
    @DisplayName("在线阅读：数字内容资源不存在（404）")
    void readWhenContentMissing() {
        // given：借阅中且本人，但图书未配置内容地址
        when(borrowRecordMapper.selectByIdForUpdate(10L)).thenReturn(mockBorrowedRecord());
        when(bookService.getBookInternal(BOOK_ID)).thenReturn(mockBook().setContentUrl(null));

        // when
        CustomException ex = assertThrows(CustomException.class, () -> service.read(10L));

        // then
        assertEquals(ErrorCode.NOT_FOUND.getCode(), ex.getCode());
    }
}
