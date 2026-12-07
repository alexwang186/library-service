package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 用户登录入参（新增登录认证）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class LoginRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 登录名
     */
    @ApiModelProperty(value = "登录名", required = true, example = "zhangxm")
    @NotBlank(message = "登录名不能为空")
    private String loginName;

    /**
     * 登录密码
     */
    @ApiModelProperty(value = "登录密码", required = true, example = "123456")
    @NotBlank(message = "登录密码不能为空")
    private String password;
}
