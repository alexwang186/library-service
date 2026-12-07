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
 * 借阅记录表
 * </p>
 *
 * <p>核心防重设计（见 DESIGN.md D6）：
 * active_book_id 列"借阅中=book_id、归还后=NULL"，配合唯一索引
 * uk_user_active(user_id,active_book_id) 模拟"部分唯一索引"——
 * MySQL 唯一索引允许任意多个 NULL，因此归还后可再次借阅同一本书（NULL 不受限），
 * 而借阅中（非 NULL）同一用户同一本书只允许一条记录，从数据库层面杜绝重复借阅。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("borrow_record")
public class BorrowRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 记录编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 借阅流水号（唯一）
     */
    private String borrowNo;

    /**
     * 借阅人编号
     */
    private Long userId;

    /**
     * 借阅人姓名（冗余快照：列表展示免跨服务查询，历史记录不受用户改名影响）
     */
    private String userName;

    /**
     * 图书编号（跨服务软引用，无外键）
     */
    private Long bookId;

    /**
     * 图书书名（冗余快照：列表展示免跨服务查询）
     */
    private String bookTitle;

    /**
     * 状态：1-借阅中 2-已归还，见 BorrowStatusEnum
     */
    private Integer status;

    /**
     * 押金（元；借阅时从钱包扣除，还书时退还或抵扣逾期费，与支付流水可对账）
     */
    private BigDecimal depositAmount;

    /**
     * 押金状态：1-押金中 2-已结清（退还/抵扣完毕），见 BorrowDepositStatusEnum
     */
    private Integer depositStatus;

    /**
     * 借阅时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date borrowTime;

    /**
     * 应还时间（借阅时间 + 借期天数）
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date dueTime;

    /**
     * 实际归还时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date returnTime;

    /**
     * 活跃借阅图书编号：借阅中=book_id，归还后置 NULL
     * （配合唯一索引 uk_user_active 实现防重复借阅，详见类注释）
     */
    private Long activeBookId;
}
