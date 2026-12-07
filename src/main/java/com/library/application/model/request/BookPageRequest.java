package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 浏览书籍查询条件入参（接口全 POST 化调整）。
 *
 * <p>分页约定（见 DESIGN.md 5.2）：分页参数（pageNo/pageSize）上移到
 * 通用分页信封 {@code CommonRequest}（与参考工程一致），本类只承载业务过滤条件：
 * 关键词模糊搜索（书名/作者/ISBN）与分类过滤。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookPageRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 关键词（模糊匹配书名/作者/ISBN）
     */
    @ApiModelProperty(value = "关键词，模糊匹配书名/作者/ISBN")
    private String keyword;

    /**
     * 分类编号（可选过滤）
     */
    @ApiModelProperty(value = "分类编号")
    private Long categoryId;
}
