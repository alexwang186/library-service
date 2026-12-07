package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 违约金出参视图对象（新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class PenaltyRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 记录编号
     */
    @ApiModelProperty(value = "违约金记录编号")
    private Long id;

    /**
     * 违约金流水号
     */
    @ApiModelProperty(value = "违约金流水号")
    private String penaltyNo;

    /**
     * 关联借阅记录编号
     */
    @ApiModelProperty(value = "关联借阅记录编号")
    private Long borrowId;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号")
    private Long bookId;

    /**
     * 图书书名
     */
    @ApiModelProperty(value = "图书书名")
    private String bookTitle;

    /**
     * 逾期天数
     */
    @ApiModelProperty(value = "逾期天数")
    private Integer overdueDays;

    /**
     * 违约金金额（元）
     */
    @ApiModelProperty(value = "违约金金额（元）")
    private BigDecimal amount;

    /**
     * 状态：1-未支付（挂账） 2-已支付
     */
    @ApiModelProperty(value = "状态：1-未支付 2-已支付")
    private Integer status;

    /**
     * 状态描述
     */
    @ApiModelProperty(value = "状态描述")
    private String statusDesc;

    /**
     * 已付/已抵扣金额（元；押金抵扣部分 + 钱包支付部分）
     */
    @ApiModelProperty(value = "已付/已抵扣金额（元）")
    private BigDecimal paidAmount;

    /**
     * 剩余待支付金额（元；= 违约金金额 - 已付/已抵扣金额，0 表示已结清）
     */
    @ApiModelProperty(value = "剩余待支付金额（元）")
    private BigDecimal remainingAmount;

    /**
     * 支付时间
     */
    @ApiModelProperty(value = "支付时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date paidTime;

    /**
     * 生成时间
     */
    @ApiModelProperty(value = "生成时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
