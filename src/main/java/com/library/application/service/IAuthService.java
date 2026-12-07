package com.library.application.service;

import com.library.application.model.request.LoginRequest;

/**
 * 认证领域服务接口
 * @author AlexWang
 */
public interface IAuthService {

    /**
     * 用户登录：校验登录名与密码，成功后签发 token
     *
     * @param request 登录入参
     * @return token（放入后续请求的 X-User 请求头）
     */
    String login(LoginRequest request);
}
