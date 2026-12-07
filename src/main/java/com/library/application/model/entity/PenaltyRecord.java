package com.library.application.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.library.infrastructure.web.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.Date;

/**
 * <p>
 * 违约金记录表（新增支付域）
 * </p>
 *
 * <p>领域说明（见 DESIGN.md D12）：
 * 归还时按逾期天数 × 日费率生成违约金记录并尝试从钱包扣除；
 * 余额不足时记录以"未支付"状态挂账，结清前禁止再次借阅。
 * bookId/bookTitle 为冗余快照（与借阅记录同策略：列表展示免联查，历史不受图书变更影响）。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("penalty_record")
public class PenaltyRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 记录编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 违约金流水号（唯一）
     */
    private String penaltyNo;

    /**
     * 关联借阅记录编号
     */
    private Long borrowId;

    /**
     * 用户编号
     */
    private Long userId;

    /**
     * 图书编号（冗余快照）
     */
    private Long bookId;

    /**
     * 图书书名（冗余快照）
     */
    private String bookTitle;

    /**
     * 逾期天数（归还时间 - 应还时间，向上取整，最少 1 天）
     */
    private Integer overdueDays;

    /**
     * 违约金金额（元 = 逾期天数 × 日费率）
     */
    private BigDecimal amount;

    /**
     * 已付/已抵扣金额（元；押金制：还书时先从押金抵扣，不足部分由 pay 接口结清）
     */
    private BigDecimal paidAmount;

    /**
     * 状态：1-未支付（挂账） 2-已支付，见 PenaltyStatusEnum
     */
    private Integer status;

    /**
     * 支付时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date paidTime;
}
