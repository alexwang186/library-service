package com.library.infrastructure.config;

import com.library.application.intercepters.UserContextInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 配置：注册用户身份拦截器。
 *
 * <p>身份机制说明（见 DESIGN.md D9/D15）：
 * 身份为登录签发的 token（X-User 请求头），拦截器委托 TokenService 解析校验后
 * 把 userId 写入 ThreadLocal 上下文，服务层统一从 UserContext 取用户编号。
 *
 * <p>单体化后所有需要用户身份的路径统一在此注册——
 * 借书卡（cards）、钱包（wallet）、支付流水（payments）、违约金（penalties）；
 * 图书浏览/详情/分类与登录（auth）无需认证，不注册。
 *
 * <p>借阅的 create/return 支持自助柜台/管理员凭证件办理，不再强制登录，
 * 因此移出拦截范围（服务层内部做身份识别与归属校验，见 DESIGN.md D17）；
 * queryCurrent/read 仍要求登录。
 *
 * <p>图书管理（books/create、books/update、books/delete）统一注册到拦截器——
 * 此前由 BookController 内手工解析 token（未登录返回默认 500 错误码，与文档承诺的 401 不一致），
 * 现与其他需登录接口一致：token 缺失/非法/过期由拦截器统一 401 拒绝，服务层从 UserContext 取用户。
 *
 * @author AlexWang
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Autowired
    private UserContextInterceptor userContextInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(userContextInterceptor)
                .addPathPatterns("/borrows/queryCurrent", "/borrows/read",
                        "/books/create", "/books/update", "/books/delete",
                        "/cards/**", "/wallet/**", "/payments/**", "/penalties/**");
    }
}
