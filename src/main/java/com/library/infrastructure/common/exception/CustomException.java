package com.library.infrastructure.common.exception;

import com.library.infrastructure.web.exception.ErrorCode;

/**
 * 业务自定义异常：携带错误码，message 为可直接展示给用户的可读文案。
 *
 * <p>用法示例：
 * <pre>
 *     // 业务冲突（如库存不足、重复借阅）
 *     throw new CustomException(ErrorCode.CONFLICT,"该书库存不足，无法借阅");
 *     // 资源不存在
 *     throw new CustomException(ErrorCode.NOT_FOUND,"图书不存在");
 * </pre>
 *
 * @author AlexWang
 */
public class CustomException extends BaseException {

    private static final long serialVersionUID = 1L;

    /**
     * 错误码（语义对齐 HTTP 状态码，见 ErrorCode 枚举）
     */
    private final Integer code;

    /**
     * 仅传消息：默认按系统错误（500）处理
     */
    public CustomException(String message) {
        this(ErrorCode.ERROR.getCode(), message);
    }

    /**
     * 传错误码 + 消息
     */
    public CustomException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * 传错误码枚举：使用枚举自带的标准描述作为消息
     */
    public CustomException(ErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getDescription());
    }

    /**
     * 传错误码枚举 + 自定义消息（推荐用法：错误码定语义，消息给细节）
     */
    public CustomException(ErrorCode errorCode, String message) {
        this(errorCode.getCode(), message);
    }

    public Integer getCode() {
        return code;
    }
}
