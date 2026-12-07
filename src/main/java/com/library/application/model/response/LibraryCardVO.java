package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 借书卡出参视图对象（新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class LibraryCardVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 卡片编号
     */
    @ApiModelProperty(value = "卡片编号")
    private Long id;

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
     * 持卡人姓名
     */
    @ApiModelProperty(value = "持卡人姓名")
    private String userName;

    /**
     * 状态：1-正常 2-已注销
     */
    @ApiModelProperty(value = "状态：1-正常 2-已注销")
    private Integer status;

    /**
     * 状态描述
     */
    @ApiModelProperty(value = "状态描述")
    private String statusDesc;

    /**
     * 办卡时间
     */
    @ApiModelProperty(value = "办卡时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date issueTime;

    /**
     * 注销时间
     */
    @ApiModelProperty(value = "注销时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date cancelTime;

    /**
     * 办卡费（元）
     */
    @ApiModelProperty(value = "办卡费（元）")
    private BigDecimal cardFee;
}
