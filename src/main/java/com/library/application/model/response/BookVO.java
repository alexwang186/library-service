package com.library.application.model.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.Date;

/**
 * 图书出参视图对象。
 *
 * <p>设计说明：VO 与实体严格分离——公开接口不返回 content_url（内容授权边界，见 DESIGN.md 6.2），
 * 实体增删字段不影响 API 契约；列表与详情复用同一 VO（规模小，单独拆列表 VO 收益低）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号")
    private Long id;

    /**
     * 书名
     */
    @ApiModelProperty(value = "书名")
    private String title;

    /**
     * 作者
     */
    @ApiModelProperty(value = "作者")
    private String author;

    /**
     * ISBN 国际标准书号
     */
    @ApiModelProperty(value = "ISBN")
    private String isbn;

    /**
     * 分类编号
     */
    @ApiModelProperty(value = "分类编号")
    private Long categoryId;

    /**
     * 分类名称
     */
    @ApiModelProperty(value = "分类名称")
    private String categoryName;

    /**
     * 出版社
     */
    @ApiModelProperty(value = "出版社")
    private String publisher;

    /**
     * 出版日期
     */
    @ApiModelProperty(value = "出版日期")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private Date publishDate;

    /**
     * 内容简介
     */
    @ApiModelProperty(value = "内容简介")
    private String description;

    /**
     * 封面地址
     */
    @ApiModelProperty(value = "封面地址")
    private String coverUrl;

    /**
     * 总副本数（电子书场景=数字授权总数）
     */
    @ApiModelProperty(value = "总副本数")
    private Integer totalCopies;

    /**
     * 可借副本数
     */
    @ApiModelProperty(value = "可借副本数")
    private Integer availableCopies;

    /**
     * 状态：1-上架 0-下架
     */
    @ApiModelProperty(value = "状态：1-上架 0-下架")
    private Integer status;
}
