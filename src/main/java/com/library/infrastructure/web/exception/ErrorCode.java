package com.library.infrastructure.web.exception;

/**
 * 统一错误码枚举。
 *
 * <p>设计说明（见 DESIGN.md 6.3）：
 * 接口统一返回 HTTP 200 + CommonResponse 信封（与参考工程一致），
 * 信封内 code 字段的语义对齐常用 HTTP 状态码，便于前端、网关、监控统一处理。
 *
 * @author AlexWang
 */
public enum ErrorCode {

    /** 成功 */
    SUCCESS(200, "成功"),

    /** 请求参数错误（参数缺失、格式非法、校验失败） */
    BAD_REQUEST(400, "请求参数错误"),

    /** 未认证（缺少或非法用户身份头） */
    UNAUTHORIZED(401, "未认证"),

    /** 无权限（操作不属于自己的资源） */
    FORBIDDEN(403, "无权限"),

    /** 资源不存在 */
    NOT_FOUND(404, "资源不存在"),

    /** 资源状态冲突（库存不足、重复借阅、重复归还等业务规则冲突） */
    CONFLICT(409, "资源状态冲突"),

    /** 系统内部错误（兜底） */
    ERROR(500, "系统内部错误");

    private final Integer code;

    private final String description;

    ErrorCode(Integer code, String description) {
        this.code = code;
        this.description = description;
    }

    public Integer getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }
}
