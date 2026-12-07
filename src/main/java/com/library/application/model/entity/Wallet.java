package com.library.application.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.library.infrastructure.web.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * <p>
 * 钱包表（新增支付域）
 * </p>
 *
 * <p>领域说明（见 DESIGN.md 4.3）：
 * 钱包按用户 1:1（uk_user_id 唯一索引），余额以 DECIMAL 精确存储；
 * 所有余额变动走原子 UPDATE（加钱无条件、扣钱带 balance >= 金额条件，见 WalletMapper），
 * 与图书库存扣减同一并发控制模式，永不透支、无需锁框架。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("wallet")
public class Wallet extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 钱包编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 用户编号（1:1，唯一）
     */
    private Long userId;

    /**
     * 余额（元，DECIMAL(12,2)，恒 >= 0）
     */
    private BigDecimal balance;
}
