package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 在线阅读入参（接口全 POST 化新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class ReadContentRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 借阅记录编号
     */
    @ApiModelProperty(value = "借阅记录编号", required = true, example = "1")
    @NotNull(message = "借阅记录编号不能为空")
    private Long borrowId;
}
