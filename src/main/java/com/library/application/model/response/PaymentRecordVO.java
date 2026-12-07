package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 支付流水出参视图对象（新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class PaymentRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 支付流水号
     */
    @ApiModelProperty(value = "支付流水号")
    private String paymentNo;

    /**
     * 流水类型：1-充值 2-办卡费 3-押金收取 4-违约金 5-退卡退款 6-押金退还
     */
    @ApiModelProperty(value = "流水类型：1-充值 2-办卡费 3-押金收取 4-违约金 5-退卡退款 6-押金退还")
    private Integer type;

    /**
     * 流水类型描述
     */
    @ApiModelProperty(value = "流水类型描述")
    private String typeDesc;

    /**
     * 方向：1-入账 2-出账
     */
    @ApiModelProperty(value = "方向：1-入账 2-出账")
    private Integer direction;

    /**
     * 方向描述
     */
    @ApiModelProperty(value = "方向描述")
    private String directionDesc;

    /**
     * 金额（元）
     */
    @ApiModelProperty(value = "金额（元）")
    private BigDecimal amount;

    /**
     * 变动后余额快照（元）
     */
    @ApiModelProperty(value = "变动后余额（元）")
    private BigDecimal balanceAfter;

    /**
     * 关联业务单号
     */
    @ApiModelProperty(value = "关联业务单号")
    private String bizNo;

    /**
     * 交易时间
     */
    @ApiModelProperty(value = "交易时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
