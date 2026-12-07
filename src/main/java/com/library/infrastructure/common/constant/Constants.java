package com.library.infrastructure.common.constant;

/**
 * 通用常量定义
 *
 * @author AlexWang
 */
public class Constants {

    /**
     * 统一响应-成功状态码
     */
    public static final Integer RESPONSE_SUCCESS_CODE = 200;

    /**
     * 统一响应-默认失败状态码
     */
    public static final Integer RESPONSE_ERROR_CODE = 500;

    /**
     * 用户身份请求头名称（携带登录签发的 token，见 TokenService/DESIGN.md D15；
     * 实际解析使用配置项 user.header，本常量保留供文档与调试引用）
     */
    public static final String USER_HEADER = "X-User";
}
