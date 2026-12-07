package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.library.application.service.impl.WalletServiceImpl;
import com.library.application.support.UserContext;
import com.library.application.mapper.WalletMapper;
import com.library.application.model.entity.Wallet;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.response.WalletVO;
import com.library.application.service.IPaymentRecordService;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 钱包服务单元测试（支付域）。
 *
 * <p>测试策略：纯 Mockito（与借阅服务测试一致），覆盖关键路径：
 * 首次充值自动开户 / 超限充值拦截 / 扣款成功 / 余额不足拦截。
 * 原子 SQL（WalletMapper 的 UPDATE）按"影响行数"约定打桩：0 行=余额不足。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class WalletServiceImplTest {

    @Mock
    private WalletMapper walletMapper;

    @Mock
    private IPaymentRecordService paymentRecordService;

    @InjectMocks
    private WalletServiceImpl service;

    private static final Long USER_ID = 1001L;

    @BeforeAll
    static void initMybatisPlus() {
        // 纯单元测试需手工装载 MP 实体元信息（lambda 列映射缓存），见借阅服务测试注释
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Wallet.class);
    }

    @BeforeEach
    void setUp() {
        UserContext.set(USER_ID);
        // @Value 字段手工注入（默认值与 application.properties 保持一致）
        ReflectionTestUtils.setField(service, "rechargeMax", new BigDecimal("10000.00"));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("首次充值：自动开户 + 原子加钱 + 落充值流水")
    void rechargeCreatesWallet() {
        // given：钱包不存在（首次 selectOne 返回 null），插入后加钱，再次查询返回新余额
        when(walletMapper.selectOne(any()))
                .thenReturn(null, new Wallet().setId(1L).setUserId(USER_ID).setBalance(new BigDecimal("100.00")));
        when(walletMapper.insert(any(Wallet.class))).thenReturn(1);
        when(walletMapper.addBalance(USER_ID, new BigDecimal("100.00"))).thenReturn(1);

        // when
        WalletVO vo = service.recharge(new BigDecimal("100.00"));

        // then：余额正确、流水为"充值/入账"
        assertEquals(USER_ID, vo.getUserId());
        assertEquals(0, new BigDecimal("100.00").compareTo(vo.getBalance()));
        verify(paymentRecordService).record(eq(USER_ID), eq(PaymentTypeEnum.RECHARGE), eq(PaymentDirectionEnum.IN),
                eq(new BigDecimal("100.00")), eq(new BigDecimal("100.00")), anyString(), any());
    }

    @Test
    @DisplayName("充值金额超过上限：参数错误（400），不触碰钱包")
    void rechargeExceedsMax() {
        CustomException ex = assertThrows(CustomException.class,
                () -> service.recharge(new BigDecimal("10000.01")));

        assertEquals(ErrorCode.BAD_REQUEST.getCode(), ex.getCode());
        verify(walletMapper, never()).addBalance(any(), any());
    }

    @Test
    @DisplayName("扣款成功：原子扣钱 + 落出账流水，返回扣款后余额")
    void deductSuccess() {
        // given：原子 UPDATE 影响 1 行，扣款后余额 80
        when(walletMapper.deductBalance(USER_ID, new BigDecimal("20.00"))).thenReturn(1);
        when(walletMapper.selectOne(any()))
                .thenReturn(new Wallet().setId(1L).setUserId(USER_ID).setBalance(new BigDecimal("80.00")));

        // when
        BigDecimal balance = service.deduct(USER_ID, new BigDecimal("20.00"), PaymentTypeEnum.CARD_FEE, "LC123");

        // then
        assertEquals(0, new BigDecimal("80.00").compareTo(balance));
        verify(paymentRecordService).record(eq(USER_ID), eq(PaymentTypeEnum.CARD_FEE), eq(PaymentDirectionEnum.OUT),
                eq(new BigDecimal("20.00")), eq(new BigDecimal("80.00")), eq("LC123"), any());
    }

    @Test
    @DisplayName("余额不足：原子 UPDATE 影响 0 行（409），不落流水")
    void deductInsufficient() {
        when(walletMapper.deductBalance(USER_ID, new BigDecimal("20.00"))).thenReturn(0);

        CustomException ex = assertThrows(CustomException.class,
                () -> service.deduct(USER_ID, new BigDecimal("20.00"), PaymentTypeEnum.CARD_FEE, "LC123"));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(paymentRecordService, never()).record(any(), any(), any(), any(), any(), anyString(), any());
    }

    @Test
    @DisplayName("入账退款（押金退还）：原子加钱 + 落入账流水，返回加钱后余额")
    void refundSuccess() {
        // given：原子加钱影响 1 行，加钱后余额 180
        when(walletMapper.addBalance(USER_ID, new BigDecimal("50.00"))).thenReturn(1);
        when(walletMapper.selectOne(any()))
                .thenReturn(new Wallet().setId(1L).setUserId(USER_ID).setBalance(new BigDecimal("180.00")));

        // when
        BigDecimal balance = service.refund(USER_ID, new BigDecimal("50.00"),
                PaymentTypeEnum.DEPOSIT_REFUND, "BR2026083000020002");

        // then：流水为"押金退还/入账"
        assertEquals(0, new BigDecimal("180.00").compareTo(balance));
        verify(paymentRecordService).record(eq(USER_ID), eq(PaymentTypeEnum.DEPOSIT_REFUND), eq(PaymentDirectionEnum.IN),
                eq(new BigDecimal("50.00")), eq(new BigDecimal("180.00")), eq("BR2026083000020002"), any());
    }
}
