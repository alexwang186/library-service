package com.library.application.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.library.infrastructure.web.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.Date;

/**
 * <p>
 * 图书表
 * </p>
 *
 * <p>领域说明（见 DESIGN.md 4.2）：
 * 电子图书馆场景下图书无物理副本，total_copies 表示"可同时借出的数字授权数"，
 * available_copies 为其剩余量，二者共同构成库存模型。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("book")
public class Book extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 书名
     */
    private String title;

    /**
     * 作者
     */
    private String author;

    /**
     * ISBN 国际标准书号（唯一）
     */
    private String isbn;

    /**
     * 分类编号（关联 book_category）
     */
    private Long categoryId;

    /**
     * 出版社
     */
    private String publisher;

    /**
     * 出版日期
     */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date publishDate;

    /**
     * 内容简介
     */
    private String description;

    /**
     * 封面地址
     */
    private String coverUrl;

    /**
     * 数字内容地址
     * 注意：仅借阅成功后经借阅服务 read 接口返回，公开的列表/详情接口一律不输出此字段
     */
    private String contentUrl;

    /**
     * 总副本数（电子书场景=可同时借出的数字授权数）
     */
    private Integer totalCopies;

    /**
     * 可借副本数（并发扣减，永不为负，见 BookMapper.deductStock）
     */
    private Integer availableCopies;

    /**
     * 状态：1-上架 0-下架，见 BookStatusEnum
     */
    private Integer status;
}
