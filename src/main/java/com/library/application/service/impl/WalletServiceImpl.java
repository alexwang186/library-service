package com.library.application.service.impl;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.support.UserContext;
import com.library.application.mapper.WalletMapper;
import com.library.application.model.entity.Wallet;
import com.library.application.model.response.WalletVO;
import com.library.application.service.IPaymentRecordService;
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
 * 钱包领域服务实现——支付域的资金核心。
 *
 * <p><b>并发与一致性设计（见 DESIGN.md D5/D11）</b>：
 * 余额变动全部走原子 UPDATE（WalletMapper）：扣钱带 {@code balance >= 金额} 条件，
 * 由数据库行锁串行化，余额永不为负、永不透支，无需任何锁框架——
 * 与图书库存扣减同一模式。扣款、写流水与调用方业务（办卡/借阅/还书）
 * 在同一本地事务内（单体化收益），任何一步失败整体回滚，无需手工补偿。
 *
 * @author AlexWang
 */
@Service
public class WalletServiceImpl extends ServiceImpl<WalletMapper, Wallet> implements IWalletService {

    @Autowired
    private WalletMapper walletMapper;

    @Autowired
    private IPaymentRecordService paymentRecordService;

    /**
     * 单次充值上限（配置项 library.payment.recharge-max，默认 10000 元，防误操作）
     */
    @Value("${library.payment.recharge-max:10000.00}")
    private BigDecimal rechargeMax;

    /**
     * 充值流程：
     * 1. 金额校验（参数注解兜底，这里再做上限校验）；
     * 2. 钱包懒创建——首次充值自动开户（并发重复由 uk_user_id 唯一索引兜底）；
     * 3. 原子加钱；
     * 4. 落支付流水（type=充值，direction=入账）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public WalletVO recharge(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomException(ErrorCode.BAD_REQUEST, "充值金额必须大于 0");
        }
        if (amount.compareTo(rechargeMax) > 0) {
            throw new CustomException(ErrorCode.BAD_REQUEST, "单次充值金额不能超过 " + rechargeMax.toPlainString() + " 元");
        }
        Long userId = UserContext.getUserId();
        // 懒开户：首次充值自动建钱包（并发重复由 uk_user_id 唯一索引兜底）
        getOrCreateWallet(userId);
        // 原子加钱（无条件 UPDATE）
        walletMapper.addBalance(userId, amount);
        Wallet wallet = getByUserId(userId);
        // 落入账流水（余额快照取加钱后的最新值）
        paymentRecordService.record(userId, PaymentTypeEnum.RECHARGE, PaymentDirectionEnum.IN,
                amount, wallet.getBalance(), generatePaymentNo(), null);
        return toVO(wallet);
    }

    /**
     * 查询当前用户钱包：未开户返回空视图（余额 0），接口语义上"没有钱包=余额 0"
     */
    @Override
    public WalletVO getWallet() {
        Wallet wallet = getByUserId(UserContext.getUserId());
        if (wallet == null) {
            return new WalletVO().setUserId(UserContext.getUserId()).setBalance(BigDecimal.ZERO);
        }
        return toVO(wallet);
    }

    /**
     * 原子扣款（办卡费/押金/违约金共用的资金出口）。
     *
     * <p>扣款失败（余额不足）抛出 409：原子 UPDATE 影响 0 行，无任何副作用；
     * 调用方事务据此整体回滚（如借书时已扣的库存），天然无"部分成功"状态。
     */
    @Override
    public BigDecimal deduct(Long userId, BigDecimal amount, PaymentTypeEnum type, String bizNo) {
        // 原子扣款：WHERE balance >= 金额，0 行即余额不足（钱包永不透支）
        int rows = walletMapper.deductBalance(userId, amount);
        if (rows == 0) {
            throw new CustomException(ErrorCode.CONFLICT, "钱包余额不足，请先充值");
        }
        Wallet wallet = getByUserId(userId);
        // 落出账流水（余额快照取扣款后的最新值）
        paymentRecordService.record(userId, type, PaymentDirectionEnum.OUT,
                amount, wallet.getBalance(), bizNo, null);
        return wallet.getBalance();
    }

    /**
     * 退卡退款：余额清零并落退款流水。
     *
     * <p>并发安全由调用方（CardServiceImpl.cancel）保证：卡注销是带状态条件的原子 UPDATE，
     * 并发注销只有一个请求成功，退款不会重复执行；zeroBalance 自身带 balance > 0 条件防御。
     */
    @Override
    public void refundAll(Long userId, BigDecimal amount, String bizNo) {
        // 余额清零：带 balance > 0 条件，防重复退款出现负余额
        walletMapper.zeroBalance(userId);
        paymentRecordService.record(userId, PaymentTypeEnum.CARD_REFUND, PaymentDirectionEnum.IN,
                amount, BigDecimal.ZERO, bizNo, null);
    }

    /**
     * 入账退款（押金退还等场景）：原子加钱并落入账流水。
     * 随调用方事务提交（与扣款同模式，见类注释）。
     */
    @Override
    public BigDecimal refund(Long userId, BigDecimal amount, PaymentTypeEnum type, String bizNo) {
        // 原子加钱（押金退还等入账场景）
        walletMapper.addBalance(userId, amount);
        Wallet wallet = getByUserId(userId);
        paymentRecordService.record(userId, type, PaymentDirectionEnum.IN,
                amount, wallet.getBalance(), bizNo, null);
        return wallet.getBalance();
    }

    @Override
    public Wallet getByUserId(Long userId) {
        return walletMapper.selectOne(Wrappers.<Wallet>lambdaQuery().eq(Wallet::getUserId, userId));
    }

    /**
     * 钱包懒创建：首次充值自动开户。
     * 并发双请求同时开户时，后插入者触发唯一索引冲突，捕获后改查已有行。
     */
    private Wallet getOrCreateWallet(Long userId) {
        Wallet wallet = getByUserId(userId);
        if (wallet != null) {
            return wallet;
        }
        Wallet fresh = new Wallet().setUserId(userId).setBalance(BigDecimal.ZERO);
        try {
            walletMapper.insert(fresh);
            return fresh;
        } catch (DuplicateKeyException e) {
            // 并发开户：唯一索引 uk_user_id 拦截，取已有钱包即可
            return getByUserId(userId);
        }
    }

    /**
     * 实体转出参 VO
     */
    private WalletVO toVO(Wallet wallet) {
        WalletVO vo = new WalletVO();
        BeanUtils.copyProperties(wallet, vo);
        return vo;
    }

    /**
     * 生成支付流水号：P + 时间戳（毫秒）+ 4 位随机数。
     * 冲突概率可忽略（约每毫秒万分之一），payment_no 唯一索引兜底。
     */
    private String generatePaymentNo() {
        return "P" + DateUtil.format(new Date(), "yyyyMMddHHmmssSSS") + RandomUtil.randomNumbers(4);
    }
}
