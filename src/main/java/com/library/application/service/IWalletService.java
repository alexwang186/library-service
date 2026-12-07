package com.library.application.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.Wallet;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.response.WalletVO;

import java.math.BigDecimal;

/**
 * 钱包领域服务接口（新增）。
 *
 * @author AlexWang
 */
public interface IWalletService extends IService<Wallet> {

    /**
     * 充值：钱包懒创建（首次充值自动开户），原子加钱并落支付流水
     *
     * @param amount 充值金额（元，大于 0，上限见配置 library.payment.recharge-max）
     * @return 充值后的钱包视图
     */
    WalletVO recharge(BigDecimal amount);

    /**
     * 查询当前用户钱包（未开户返回空视图：余额 0）
     */
    WalletVO getWallet();

    /**
     * 原子扣款：扣办卡费/押金/违约金并落支付流水。
     * 余额不足时抛出 409 业务异常（原子 UPDATE 保证并发下永不透支）。
     *
     * @param userId 用户编号
     * @param amount 扣款金额（元，大于 0）
     * @param type   流水类型（CARD_FEE/DEPOSIT/PENALTY）
     * @param bizNo  关联业务单号
     * @return 扣款后余额
     */
    BigDecimal deduct(Long userId, BigDecimal amount, PaymentTypeEnum type, String bizNo);

    /**
     * 退卡退款：钱包余额清零并落退款流水（仅注销借书卡时调用）
     *
     * @param userId 用户编号
     * @param amount 退款金额（元，等于退款前钱包余额）
     * @param bizNo  关联业务单号（卡号）
     */
    void refundAll(Long userId, BigDecimal amount, String bizNo);

    /**
     * 入账退款：原子加钱并落入账流水（押金退还等退款场景）。
     *
     * @param userId 用户编号
     * @param amount 入账金额（元，大于 0）
     * @param type   流水类型（DEPOSIT_REFUND 等）
     * @param bizNo  关联业务单号
     * @return 入账后余额
     */
    BigDecimal refund(Long userId, BigDecimal amount, PaymentTypeEnum type, String bizNo);

    /**
     * 按用户查询钱包（内部用，可能为 null）
     */
    Wallet getByUserId(Long userId);
}
