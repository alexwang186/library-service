package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.library.application.service.impl.PenaltyRecordServiceImpl;
import com.library.application.support.UserContext;
import com.library.application.mapper.PenaltyRecordMapper;
import com.library.application.model.entity.PenaltyRecord;
import com.library.application.model.entity.Wallet;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.enums.PenaltyStatusEnum;
import com.library.application.model.response.PenaltyRecordVO;
import com.library.application.service.IPaymentRecordService;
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

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 违约金服务单元测试（押金制）。
 *
 * <p>覆盖关键路径：押金全额抵扣 / 押金部分抵扣+钱包补足 / 押金部分抵扣+剩余挂账 /
 * 支付剩余部分 / 重复支付拦截 / 越权支付 / 支付时余额不足 /
 * 并发重复支付由行级锁（selectByIdForUpdate）串行化拦截（杜绝双重扣款） /
 * 状态更新影响 0 行兜底（异常回滚钱包扣款）。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class PenaltyRecordServiceImplTest {

    @Mock
    private PenaltyRecordMapper penaltyRecordMapper;

    @Mock
    private IWalletService walletService;

    @Mock
    private IPaymentRecordService paymentRecordService;

    @InjectMocks
    private PenaltyRecordServiceImpl service;

    private static final Long USER_ID = 1003L;
    private static final BigDecimal AMOUNT = new BigDecimal("73.00");
    private static final BigDecimal OFFSET = new BigDecimal("50.00");
    private static final BigDecimal REMAINING = new BigDecimal("23.00");

    @BeforeAll
    static void initMybatisPlus() {
        // 纯单元测试需手工装载 MP 实体元信息（lambda 列映射缓存），见借阅服务测试注释
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), PenaltyRecord.class);
    }

    @BeforeEach
    void setUp() {
        UserContext.set(USER_ID);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("押金全额抵扣：违约金即时结清，不触碰钱包")
    void createAndSettleFullyOffset() {
        // given：逾期费 73 全部由押金抵扣（offset=73）
        when(penaltyRecordMapper.insert(any(PenaltyRecord.class))).thenAnswer(invocation -> {
            invocation.<PenaltyRecord>getArgument(0).setId(1L);
            return 1;
        });
        when(walletService.getByUserId(USER_ID))
                .thenReturn(new Wallet().setId(3L).setUserId(USER_ID).setBalance(new BigDecimal("7.50")));
        when(penaltyRecordMapper.update(any(), any())).thenReturn(1);

        // when
        PenaltyRecordVO vo = service.createAndSettle(3L, USER_ID, 7L, "明朝那些事儿", 73, AMOUNT, AMOUNT);

        // then：状态已支付、已抵扣金额 = 全额、剩余 0；押金抵扣落流水、不扣钱包
        assertEquals(PenaltyStatusEnum.PAID.getCode(), vo.getStatus());
        assertEquals(0, AMOUNT.compareTo(vo.getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getRemainingAmount()));
        verify(paymentRecordService).record(eq(USER_ID), eq(PaymentTypeEnum.PENALTY), eq(PaymentDirectionEnum.OUT),
                eq(AMOUNT), eq(new BigDecimal("7.50")), anyString(), eq("押金抵扣"));
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("押金部分抵扣+钱包补足：剩余 23 元从钱包扣除后全部结清")
    void createAndSettlePartialThenWalletPaid() {
        // given：押金抵扣 50，剩余 23 从钱包扣款成功
        when(penaltyRecordMapper.insert(any(PenaltyRecord.class))).thenAnswer(invocation -> {
            invocation.<PenaltyRecord>getArgument(0).setId(1L);
            return 1;
        });
        when(walletService.getByUserId(USER_ID))
                .thenReturn(new Wallet().setId(3L).setUserId(USER_ID).setBalance(new BigDecimal("7.50")));
        when(walletService.deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString()))
                .thenReturn(new BigDecimal("0.00"));
        when(penaltyRecordMapper.update(any(), any())).thenReturn(1);

        // when
        PenaltyRecordVO vo = service.createAndSettle(3L, USER_ID, 7L, "明朝那些事儿", 73, AMOUNT, OFFSET);

        // then：全部结清，已付 = 73
        assertEquals(PenaltyStatusEnum.PAID.getCode(), vo.getStatus());
        assertEquals(0, AMOUNT.compareTo(vo.getPaidAmount()));
        verify(walletService).deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString());
    }

    @Test
    @DisplayName("押金部分抵扣+钱包余额不足：剩余 23 元挂账（不向归还流程抛异常）")
    void createAndSettlePartialThenUnpaid() {
        // given：押金抵扣 50，剩余 23 扣款失败（余额不足）
        when(penaltyRecordMapper.insert(any(PenaltyRecord.class))).thenAnswer(invocation -> {
            invocation.<PenaltyRecord>getArgument(0).setId(1L);
            return 1;
        });
        when(walletService.getByUserId(USER_ID))
                .thenReturn(new Wallet().setId(3L).setUserId(USER_ID).setBalance(new BigDecimal("7.50")));
        when(walletService.deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString()))
                .thenThrow(new CustomException(ErrorCode.CONFLICT, "钱包余额不足，请先充值"));

        // when：不抛异常（归还流程不受影响）
        PenaltyRecordVO vo = service.createAndSettle(3L, USER_ID, 7L, "明朝那些事儿", 73, AMOUNT, OFFSET);

        // then：挂账，已抵扣 50、剩余 23
        assertEquals(PenaltyStatusEnum.UNPAID.getCode(), vo.getStatus());
        assertEquals(0, OFFSET.compareTo(vo.getPaidAmount()));
        assertEquals(0, REMAINING.compareTo(vo.getRemainingAmount()));
    }

    @Test
    @DisplayName("支付违约金：只扣剩余部分（23 元），状态置为已支付")
    void payRemaining() {
        // given：锁行读返回挂账记录（金额 73、已抵扣 50）
        PenaltyRecord record = new PenaltyRecord()
                .setId(1L)
                .setPenaltyNo("PE2026091600010001")
                .setUserId(USER_ID)
                .setOverdueDays(73)
                .setAmount(AMOUNT)
                .setPaidAmount(OFFSET)
                .setStatus(PenaltyStatusEnum.UNPAID.getCode());
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(record);
        when(walletService.deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString()))
                .thenReturn(new BigDecimal("0.00"));
        when(penaltyRecordMapper.update(any(), any())).thenReturn(1);

        // when
        PenaltyRecordVO vo = service.pay(1L);

        // then：只扣剩余 23，绝不重复收已抵扣的 50
        assertEquals(PenaltyStatusEnum.PAID.getCode(), vo.getStatus());
        assertEquals(0, AMOUNT.compareTo(vo.getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(vo.getRemainingAmount()));
        verify(walletService).deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString());
    }

    @Test
    @DisplayName("并发重复支付：锁行读返回已结清状态拦截（409），不扣款（杜绝双重扣款）")
    void payConcurrentDuplicateByRowLock() {
        // given：前一个并发请求已提交（状态=已支付），本请求锁行后读到最新状态
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(new PenaltyRecord()
                .setId(1L)
                .setUserId(USER_ID)
                .setStatus(PenaltyStatusEnum.PAID.getCode()));

        CustomException ex = assertThrows(CustomException.class, () -> service.pay(1L));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("重复支付：已结清记录拦截（409），不扣款")
    void payAlreadyPaid() {
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(new PenaltyRecord()
                .setId(1L)
                .setUserId(USER_ID)
                .setStatus(PenaltyStatusEnum.PAID.getCode()));

        CustomException ex = assertThrows(CustomException.class, () -> service.pay(1L));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("支付他人违约金：越权拦截（403）")
    void payOthers() {
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(new PenaltyRecord()
                .setId(1L)
                .setUserId(9999L)
                .setStatus(PenaltyStatusEnum.UNPAID.getCode()));

        CustomException ex = assertThrows(CustomException.class, () -> service.pay(1L));

        assertEquals(ErrorCode.FORBIDDEN.getCode(), ex.getCode());
        verify(walletService, never()).deduct(anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("支付时余额不足：异常传播（409），状态保持未支付")
    void payInsufficient() {
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(new PenaltyRecord()
                .setId(1L)
                .setPenaltyNo("PE2026091600010001")
                .setUserId(USER_ID)
                .setAmount(AMOUNT)
                .setPaidAmount(OFFSET)
                .setStatus(PenaltyStatusEnum.UNPAID.getCode()));
        when(walletService.deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString()))
                .thenThrow(new CustomException(ErrorCode.CONFLICT, "钱包余额不足，请先充值"));

        CustomException ex = assertThrows(CustomException.class, () -> service.pay(1L));

        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
        verify(penaltyRecordMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("支付时状态更新影响 0 行：兜底拦截（409），异常回滚钱包扣款（防御性幂等）")
    void payUpdateZeroRows() {
        // given：锁行读返回挂账记录，扣款成功，但条件更新影响 0 行（锁行内不应出现，防御性兜底）
        when(penaltyRecordMapper.selectByIdForUpdate(1L)).thenReturn(new PenaltyRecord()
                .setId(1L)
                .setPenaltyNo("PE2026091600010001")
                .setUserId(USER_ID)
                .setAmount(AMOUNT)
                .setPaidAmount(OFFSET)
                .setStatus(PenaltyStatusEnum.UNPAID.getCode()));
        when(walletService.deduct(eq(USER_ID), eq(REMAINING), eq(PaymentTypeEnum.PENALTY), anyString()))
                .thenReturn(new BigDecimal("0.00"));
        when(penaltyRecordMapper.update(any(), any())).thenReturn(0);

        CustomException ex = assertThrows(CustomException.class, () -> service.pay(1L));

        // then：异常传播触发事务回滚，钱包扣款一并撤销，不会"扣了钱没结清"
        assertEquals(ErrorCode.CONFLICT.getCode(), ex.getCode());
    }
}
