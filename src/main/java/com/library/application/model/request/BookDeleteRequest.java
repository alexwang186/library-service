package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 删除图书入参（图书管理接口新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookDeleteRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号", required = true, example = "1")
    @NotNull(message = "id为必传字段，不能为空")
    private Long id;
}
