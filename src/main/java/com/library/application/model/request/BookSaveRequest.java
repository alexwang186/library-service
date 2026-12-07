package com.library.application.model.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.util.Date;

/**
 * 图书新增/修改入参（图书管理接口新增，参考 QisTradeFlowSearchReq 风格）。
 *
 * <p>create 时 id 不传；update 时 id 必传。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookSaveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号（修改时必传）
     */
    @ApiModelProperty(value = "图书编号（修改时必传）", example = "1")
    private Long id;

    /**
     * 书名
     */
    @ApiModelProperty(value = "书名", required = true, example = "Java编程思想")
    @NotBlank(message = "书名不能为空")
    private String title;

    /**
     * 作者
     */
    @ApiModelProperty(value = "作者", required = true, example = "Bruce Eckel")
    @NotBlank(message = "作者不能为空")
    private String author;

    /**
     * ISBN 国际标准书号（唯一）
     */
    @ApiModelProperty(value = "ISBN（唯一）", example = "9787111213826")
    private String isbn;

    /**
     * 分类编号
     */
    @ApiModelProperty(value = "分类编号", example = "1")
    private Long categoryId;

    /**
     * 出版社
     */
    @ApiModelProperty(value = "出版社", example = "机械工业出版社")
    private String publisher;

    /**
     * 出版日期
     */
    @ApiModelProperty(value = "出版日期", example = "2007-06-01")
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
     * 数字内容地址（仅借阅后经 read 接口返回）
     */
    @ApiModelProperty(value = "数字内容地址")
    private String contentUrl;

    /**
     * 总副本数（电子书场景=数字授权总数）
     */
    @ApiModelProperty(value = "总副本数（数字授权总数）", example = "5")
    private Integer totalCopies;

    /**
     * 可借副本数（不传时默认等于总副本数）
     */
    @ApiModelProperty(value = "可借副本数（不传时默认等于总副本数）", example = "5")
    private Integer availableCopies;

    /**
     * 状态：1-上架 0-下架（不传时默认上架）
     */
    @ApiModelProperty(value = "状态：1-上架 0-下架", example = "1")
    private Integer status;
}
