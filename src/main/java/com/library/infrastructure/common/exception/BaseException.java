package com.library.infrastructure.common.exception;

/**
 * 基础异常。
 * 系统中所有自定义异常均继承自它，由 {@link com.library.infrastructure.web.exception.GlobalExceptionHandler} 统一拦截处理，
 * 好处：业务代码只需抛出语义化异常，不必关心如何转化为响应报文。
 *
 * @author AlexWang
 */
public class BaseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BaseException() {
        super();
    }

    public BaseException(String message) {
        super(message);
    }

    public BaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
