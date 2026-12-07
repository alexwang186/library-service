package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 查询书籍详情入参（接口全 POST 化新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookDetailRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号", required = true, example = "1")
    @NotNull(message = "图书编号不能为空")
    private Long bookId;
}
