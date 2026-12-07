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
 * 借书卡表（新增支付域）
 * </p>
 *
 * <p>防一人多卡设计（与 borrow_record 同一模式，见 DESIGN.md D6）：
 * active_user_id 列"办卡时=user_id、注销时=NULL"，配合唯一索引
 * uk_card_active(active_user_id) 模拟"部分唯一索引"——MySQL 唯一索引允许任意多个 NULL，
 * 因此注销后可再次办卡（NULL 不受限），而正常状态下一用户只允许一张卡，
 * 从数据库层面杜绝并发重复办卡。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("library_card")
public class LibraryCard extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 卡片编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 卡号（唯一，LC 前缀）
     */
    private String cardNo;

    /**
     * 持卡人编号
     */
    private Long userId;

    /**
     * 持卡人姓名（冗余快照：历史记录不受用户改名影响）
     */
    private String userName;

    /**
     * 状态：1-正常 2-已注销，见 CardStatusEnum
     */
    private Integer status;

    /**
     * 办卡时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date issueTime;

    /**
     * 注销时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date cancelTime;

    /**
     * 办卡费快照（元，办卡时实际扣除金额，与支付流水可对账）
     */
    private BigDecimal cardFee;

    /**
     * 活跃持卡人编号：办卡时=user_id，注销后置 NULL
     * （配合唯一索引 uk_card_active 实现防一人多卡，详见类注释）
     */
    private Long activeUserId;
}
