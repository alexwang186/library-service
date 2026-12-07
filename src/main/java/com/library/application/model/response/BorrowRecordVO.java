package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 借阅记录出参视图对象。
 *
 * <p>overdue（是否逾期）为计算属性：借阅中且当前时间晚于应还时间即逾期，
 * 不落库、无定时任务（见 DESIGN.md D7）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BorrowRecordVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 记录编号
     */
    @ApiModelProperty(value = "借阅记录编号")
    private Long id;

    /**
     * 借阅流水号
     */
    @ApiModelProperty(value = "借阅流水号")
    private String borrowNo;

    /**
     * 借阅人编号
     */
    @ApiModelProperty(value = "借阅人编号")
    private Long userId;

    /**
     * 借阅人姓名
     */
    @ApiModelProperty(value = "借阅人姓名")
    private String userName;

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
     * 状态：1-借阅中 2-已归还
     */
    @ApiModelProperty(value = "状态：1-借阅中 2-已归还")
    private Integer status;

    /**
     * 状态描述
     */
    @ApiModelProperty(value = "状态描述")
    private String statusDesc;

    /**
     * 押金（元；借阅时支付，还书时退还或抵扣逾期费）
     */
    @ApiModelProperty(value = "押金（元）")
    private BigDecimal depositAmount;

    /**
     * 押金状态：1-押金中 2-已结清
     */
    @ApiModelProperty(value = "押金状态：1-押金中 2-已结清")
    private Integer depositStatus;

    /**
     * 押金状态描述
     */
    @ApiModelProperty(value = "押金状态描述")
    private String depositStatusDesc;

    /**
     * 借阅时间
     */
    @ApiModelProperty(value = "借阅时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date borrowTime;

    /**
     * 应还时间
     */
    @ApiModelProperty(value = "应还时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date dueTime;

    /**
     * 实际归还时间
     */
    @ApiModelProperty(value = "实际归还时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date returnTime;

    /**
     * 是否逾期（计算属性）
     */
    @ApiModelProperty(value = "是否逾期")
    private Boolean overdue;

    /**
     * 逾期天数（新增；未逾期为 null，逾期最少 1 天，向上取整）
     */
    @ApiModelProperty(value = "逾期天数（未逾期为 null）")
    private Integer overdueDays;

    /**
     * 预计违约金（元；新增；= 逾期天数 × 日费率，归还时按实际天数结算；未逾期为 null）
     */
    @ApiModelProperty(value = "预计违约金（元，未逾期为 null）")
    private BigDecimal penaltyAmount;
}
