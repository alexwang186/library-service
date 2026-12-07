package com.library.application.controller;

import com.library.application.model.request.LoginRequest;
import com.library.application.service.IAuthService;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 用户认证 前端控制器
 * 登录成功后返回 token，后续所有需要身份的请求把 token 放入 X-User 请求头
 * （配置项 user.header），由拦截器经 TokenService 解析校验。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@RestController
@RequestMapping("/auth")
@Api(tags = "用户认证")
public class AuthController {

    @Autowired
    private IAuthService authService;

    /**
     * 用户登录（获取 token）
     */
    @PostMapping("/login")
    @ApiOperation(value = "用户登录", notes = "校验登录名与密码，成功返回 token；后续请求放入 X-User 请求头")
    public CommonResponse<String> login(@Valid @RequestBody LoginRequest request) {
        return CommonResponse.successWithData(authService.login(request));
    }


}
