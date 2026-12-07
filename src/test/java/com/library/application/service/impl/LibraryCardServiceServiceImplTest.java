package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.entity.LibraryUser;
import com.library.application.service.impl.LibraryCardServiceServiceImpl;
import com.library.application.support.UserContext;
import com.library.application.mapper.LibraryCardMapper;
import com.library.application.mapper.PenaltyRecordMapper;
import com.library.application.model.entity.LibraryCard;
import com.library.application.model.entity.Wallet;
import com.library.application.model.response.CancelCardVO;
import com.library.application.model.response.LibraryCardVO;
import com.library.application.service.IWalletService;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.web.exception.ErrorCode;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 借书卡服务单元测试（支付域）。
 *
 * <p>覆盖关键路径：办卡成功 / 重复办卡拦截 / 退卡退款成功 /
 * 有借阅中图书禁止退卡 / 有未支付违约金禁止退卡。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class LibraryCardServiceServiceImplTest {

    @Mock
    private LibraryCardMapper libraryCardMapper;

    @Mock
    private BorrowRecordMapper borrowRecordMapper;

    @Mock
    private PenaltyRecordMapper penaltyRecordMapper;

    @Mock
    private LibraryUserMapper libraryUserMapper;

    @Mock
    private IWalletService walletService;

    @InjectMocks
    private LibraryCardServiceServiceImpl service;

    private static final Long USER_ID = 1001L;
    private static final BigDecimal CARD_FEE = new BigDecimal("20.00");

    @BeforeAll
    static void initMybatisPlus() {
        // 纯单元测试需手工装载 MP 实体元信息（lambda 列映射缓存），见借阅服务测试注释
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), LibraryCard.class);
    }

    @BeforeEach
    void setUp() {
        UserContext.set(USER_ID);
        // @Value 字段手工注入（默认值与 application.properties 保持一致）
        ReflectionTestUtils.setField(service, "cardFee", CARD_FEE);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("办卡成功：扣办卡费 + 发卡，卡号 LC 前缀、状态正常")
    void applySuccess() {
        // given：无正常卡、用户存在、扣款成功、插入成功
        when(libraryCardMapper.selectOne(any())).thenReturn(null);
        when(libraryUserMapper.selectById(USER_ID)).thenReturn(new LibraryUser().setId(USER_ID).setName("张小明"));
        when(walletService.deduct(eq(USER_ID), eq(CARD_FEE), any(), any()))
                .thenReturn(new BigDecimal("80.00"));
        when(libraryCardMapper.insert(any(LibraryCard.class))).thenAnswer(invocation -> {
            LibraryCard card = invocation.getArgument(0);
            card.setId(1L);
            return 1;
        });

        // when
        LibraryCardVO vo = service.apply();

        // then：卡号 LC 前缀、持卡人姓名快照、办卡费快照正确
        assertNotNull(vo);
        assertTrue(vo.getCardNo().startsWith("LC"));
        assertEquals("张小明", vo.getUserName());
        assertEquals(1, vo.getStatus());
        assertEquals(0, CARD_FEE.compareTo(vo.getCardFee()));
        verify(walletService).deduct(eq(USER_ID), eq(CARD_FEE), any(), any());
    }

    @Test
    @DisplayName("重复办卡：已有正常卡直接拦截（409），不扣款")
    void applyDuplicate() {
        when(libraryCardMapper.selectOne(any()))
                .thenReturn(new LibraryCard().setId(1L).setCardNo("LC20260901000001").setUserId(USER_ID));

        CustomException ex = assertThrows(CustomException.class, () -> service.apply());

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).deduct(anyLong(), any(), any(), any());
    }

    /**
     * 构造当前用户（退卡流程先锁用户行）
     */
    private LibraryUser mockUser() {
        return new LibraryUser().setId(USER_ID).setName("张小明");
    }

    @Test
    @DisplayName("退卡退款成功：注销卡 + 钱包余额全额退回")
    void cancelWithRefund() {
        // given：锁用户行通过、正常卡、无借阅中、无未支付违约金、原子注销影响 1 行、钱包余额 10.50
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(libraryCardMapper.selectOne(any()))
                .thenReturn(new LibraryCard().setId(1L).setCardNo("LC20260901000001").setUserId(USER_ID));
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(penaltyRecordMapper.selectCount(any())).thenReturn(0L);
        when(libraryCardMapper.update(any(), any())).thenReturn(1);
        when(walletService.getByUserId(USER_ID))
                .thenReturn(new Wallet().setId(1L).setUserId(USER_ID).setBalance(new BigDecimal("10.50")));

        // when
        CancelCardVO vo = service.cancel();

        // then：退款金额 = 余额 10.50，余额清零
        assertEquals(0, new BigDecimal("10.50").compareTo(vo.getRefundAmount()));
        assertEquals(2, vo.getStatus());
        verify(walletService).refundAll(eq(USER_ID), eq(new BigDecimal("10.50")), eq("LC20260901000001"));
    }

    @Test
    @DisplayName("有借阅中图书：禁止退卡（409），不退款")
    void cancelWithActiveBorrow() {
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(libraryCardMapper.selectOne(any()))
                .thenReturn(new LibraryCard().setId(1L).setCardNo("LC20260901000001").setUserId(USER_ID));
        when(borrowRecordMapper.selectCount(any())).thenReturn(1L);

        CustomException ex = assertThrows(CustomException.class, () -> service.cancel());

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).refundAll(anyLong(), any(), any());
    }

    @Test
    @DisplayName("有未支付违约金：禁止退卡（409），不退款")
    void cancelWithUnpaidPenalty() {
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(libraryCardMapper.selectOne(any()))
                .thenReturn(new LibraryCard().setId(1L).setCardNo("LC20260901000001").setUserId(USER_ID));
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(penaltyRecordMapper.selectCount(any())).thenReturn(1L);

        CustomException ex = assertThrows(CustomException.class, () -> service.cancel());

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).refundAll(anyLong(), any(), any());
    }

    @Test
    @DisplayName("未办卡退卡：无正常卡直接拦截（409）")
    void cancelWithoutCard() {
        when(libraryUserMapper.selectByIdForUpdate(USER_ID)).thenReturn(mockUser());
        when(libraryCardMapper.selectOne(any())).thenReturn(null);

        CustomException ex = assertThrows(CustomException.class, () -> service.cancel());

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
    }
}
