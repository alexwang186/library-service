package com.library.infrastructure.web.exception;

import com.library.infrastructure.common.exception.BaseException;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.web.domain.CommonResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;

/**
 * 全局异常处理器（按参考工程 qoms 的 GlobalExceptionHandler 结构增强）。
 *
 * <p>处理原则（与参考工程一致）：
 * 1. 业务异常（CustomException）→ 原样透出错误码与可读消息（code 为 null 时退化为默认 500）；
 * 2. 参数校验异常（BindException / MethodArgumentNotValidException）→ 取第一条校验失败消息；
 * 3. 路径不存在（NoHandlerFoundException）→ 404（说明见下方方法注释）；
 * 4. 其余未预期异常 → 记录完整堆栈（便于排查），对外仅返回通用文案（不泄漏内部细节）。
 *
 * @author AlexWang
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 基础异常（所有自定义异常的兜底分支）
     */
    @ExceptionHandler(BaseException.class)
    public CommonResponse<Void> baseException(BaseException e) {
        return CommonResponse.error(e.getMessage());
    }

    /**
     * 业务异常：携带错误码，优先透出
     */
    @ExceptionHandler(CustomException.class)
    public CommonResponse<Void> businessException(CustomException e) {
        if (e.getCode() == null) {
            return CommonResponse.error(e.getMessage());
        }
        return CommonResponse.error(e.getCode(), e.getMessage());
    }

    /**
     * 路径不存在异常（参考工程同名处理方法）。
     *
     * <p>说明：仅在开启 spring.mvc.throw-exception-if-no-handler-found=true 时生效；
     * 本工程为保留 Swagger UI 静态资源未开启该开关（开启需同时关闭静态资源映射），
     * 未匹配路径默认由容器返回 404。此处理方法作为演进预留。
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    public CommonResponse<Void> handlerNoFoundException(NoHandlerFoundException e) {
        log.error(e.getMessage(), e);
        return CommonResponse.error(ErrorCode.NOT_FOUND.getCode(), "路径不存在，请检查请求路径是否正确");
    }

    /**
     * 参数校验异常（@RequestBody + @Valid 场景）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public CommonResponse<Void> validExceptionHandler(MethodArgumentNotValidException e) {
        log.error(e.getMessage(), e);
        String message = e.getBindingResult().getFieldError() != null
                ? e.getBindingResult().getFieldError().getDefaultMessage()
                : ErrorCode.BAD_REQUEST.getDescription();
        return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), message);
    }

    /**
     * 参数绑定异常（GET 表单参数绑定 + @Valid 场景）
     */
    @ExceptionHandler(BindException.class)
    public CommonResponse<Void> validatedBindException(BindException e) {
        log.error(e.getMessage(), e);
        String message = e.getAllErrors() != null && !e.getAllErrors().isEmpty()
                ? e.getAllErrors().get(0).getDefaultMessage()
                : ErrorCode.BAD_REQUEST.getDescription();
        return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), message);
    }

    /**
     * 兜底异常：记录完整堆栈，对外不暴露内部细节
     */
    @ExceptionHandler(Exception.class)
    public CommonResponse<Void> handleException(Exception e) {
        log.error(e.getMessage(), e);
        return CommonResponse.error(ErrorCode.ERROR.getCode(), "系统内部错误，请稍后重试");
    }
}
