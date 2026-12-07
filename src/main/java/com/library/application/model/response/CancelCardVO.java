package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 退卡结果出参视图对象（新增）。
 *
 * <p>退卡退款说明（见 DESIGN.md D13）：注销卡后钱包全部余额退回原支付渠道，
 * refundAmount 为本次实际退款金额，与支付流水（type=退卡退款，direction=入账）对应。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class CancelCardVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 卡号
     */
    @ApiModelProperty(value = "卡号")
    private String cardNo;

    /**
     * 持卡人编号
     */
    @ApiModelProperty(value = "持卡人编号")
    private Long userId;

    /**
     * 状态：2-已注销
     */
    @ApiModelProperty(value = "状态：2-已注销")
    private Integer status;

    /**
     * 状态描述
     */
    @ApiModelProperty(value = "状态描述")
    private String statusDesc;

    /**
     * 注销时间
     */
    @ApiModelProperty(value = "注销时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date cancelTime;

    /**
     * 本次退款金额（元，钱包余额全额退回）
     */
    @ApiModelProperty(value = "退款金额（元）")
    private BigDecimal refundAmount;
}
