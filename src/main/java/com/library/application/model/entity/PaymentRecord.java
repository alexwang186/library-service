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
 * 支付流水表（新增支付域）
 * </p>
 *
 * <p>领域说明（见 DESIGN.md 4.3）：
 * 钱包的每一笔资金变动落一条流水：type 表达业务场景，direction 表达余额增减方向，
 * amount 恒为正数，balance_after 为变动后的余额快照，biz_no 关联业务单号
 * （充值单号/卡号/借阅流水号/违约金流水号）——三者配合可完整还原资金轨迹、支持对账。
 * 流水只追加、不修改（附录记录）。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("payment_record")
public class PaymentRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 流水编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 支付流水号（唯一）
     */
    private String paymentNo;

    /**
     * 用户编号
     */
    private Long userId;

    /**
     * 流水类型：1-充值 2-办卡费 3-押金收取 4-违约金 5-退卡退款 6-押金退还，见 PaymentTypeEnum
     */
    private Integer type;

    /**
     * 方向：1-入账（余额增加） 2-出账（余额减少），见 PaymentDirectionEnum
     */
    private Integer direction;

    /**
     * 金额（元，恒为正数，方向由 direction 表达）
     */
    private BigDecimal amount;

    /**
     * 变动后余额快照（元，用于对账与流水轨迹还原）
     */
    private BigDecimal balanceAfter;

    /**
     * 关联业务单号（充值单号/卡号/借阅流水号/违约金流水号）
     */
    private String bizNo;
}
