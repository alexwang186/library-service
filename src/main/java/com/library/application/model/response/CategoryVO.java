package com.library.application.model.response;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 图书分类出参视图对象（供浏览页分类筛选下拉使用）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class CategoryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 分类编号
     */
    @ApiModelProperty(value = "分类编号")
    private Long id;

    /**
     * 分类名称
     */
    @ApiModelProperty(value = "分类名称")
    private String name;

    /**
     * 分类描述
     */
    @ApiModelProperty(value = "分类描述")
    private String description;

    /**
     * 排序号
     */
    @ApiModelProperty(value = "排序号")
    private Integer sort;
}
