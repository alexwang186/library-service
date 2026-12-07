package com.library.application.intercepters;

import com.library.application.support.UserContext;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.security.MyUserDetails;
import com.library.infrastructure.security.service.TokenService;
import com.library.infrastructure.web.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 用户身份拦截器：解析并校验 X-User 请求头中的 token，把用户编号写入 UserContext。
 *
 * 认证改造：身份从"上游透传的用户编号"升级为"登录签发的 token"——
 * 本拦截器委托 TokenService 解析校验（Base64 解码 + 有效期检查），
 * 校验通过后仅把 userId 写入 ThreadLocal 上下文，服务层感知不变；
 * token 缺失/非法/过期统一以 401 拒绝，服务层无需再判空。
 *
 * @author AlexWang
 */
@Component
public class UserContextInterceptor implements HandlerInterceptor {

    @Autowired
    private TokenService tokenService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // TokenService 返回 null = 未携带 token；非法/过期在 TokenService 内直接抛 401
        MyUserDetails loginUser = tokenService.getLoginUser(request);
        if (loginUser == null || loginUser.getUser() == null || loginUser.getUser().getUserId() == null) {
            throw new CustomException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        UserContext.set(loginUser.getUser().getUserId());
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 必须清理 ThreadLocal，防止线程池复用导致用户身份串号
        UserContext.clear();
    }
}
