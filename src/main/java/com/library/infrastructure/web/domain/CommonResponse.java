package com.library.infrastructure.web.domain;

import com.library.infrastructure.common.constant.Constants;
import com.library.infrastructure.web.exception.ErrorCode;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应
 *
 * <p>设计说明（见 DESIGN.md 6.2）：
 * 沿用参考工程 qoms 的 CommonResponse 风格（code/msg/data/total），
 * 精简掉面向批量导入场景的 successCount/failCount 字段——图书馆接口无批量语义，
 * 冗余字段只会污染契约。
 *
 * @author AlexWang
 */
@Data
@ApiModel(value = "CommonResponse", description = "统一返回参数")
public class CommonResponse<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 数据总数（分页场景返回，非分页场景为 null）
     */
    @ApiModelProperty(value = "数据总数")
    private Long total;

    /**
     * 返回消息
     */
    @ApiModelProperty(value = "返回消息")
    private String msg;

    /**
     * 返回状态码（200 成功，其余见 ErrorCode）
     */
    @ApiModelProperty(value = "返回状态码")
    private Integer code;

    /**
     * 返回数据
     */
    @ApiModelProperty(value = "返回数据")
    private T data;

    /**
     * 表示一个空消息
     */
    public CommonResponse() {
    }

    public CommonResponse(Integer code, String msg) {
        this.msg = msg;
        this.code = code;
    }

    public CommonResponse(Integer code, String msg, T data) {
        this.msg = msg;
        this.code = code;
        this.data = data;
    }

    public CommonResponse(Integer code, String msg, T data, Long total) {
        this.total = total;
        this.msg = msg;
        this.code = code;
        this.data = data;
    }

    /**
     * 返回成功消息
     */
    public static CommonResponse<Void> success() {
        return new CommonResponse<>(Constants.RESPONSE_SUCCESS_CODE, "success");
    }

    /**
     * 返回成功消息（自定义文案）
     */
    public static CommonResponse<Void> success(String msg) {
        return new CommonResponse<>(Constants.RESPONSE_SUCCESS_CODE, msg);
    }

    /**
     * 返回成功数据（非分页场景）
     */
    public static <T> CommonResponse<T> successWithData(T data) {
        return new CommonResponse<>(Constants.RESPONSE_SUCCESS_CODE, "success", data);
    }

    /**
     * 返回成功数据 + 总数（分页场景）
     */
    public static <T> CommonResponse<T> success(T data, Long total) {
        return new CommonResponse<>(Constants.RESPONSE_SUCCESS_CODE, "success", data, total);
    }

    /**
     * 返回错误消息（默认 500）
     */
    public static CommonResponse<Void> error(String msg) {
        return new CommonResponse<>(Constants.RESPONSE_ERROR_CODE, msg);
    }

    /**
     * 返回错误消息（指定错误码）
     */
    public static CommonResponse<Void> error(Integer code, String msg) {
        return new CommonResponse<>(code, msg);
    }

    /**
     * 返回错误消息（错误码枚举）
     */
    public static CommonResponse<Void> error(ErrorCode errorCode) {
        return new CommonResponse<>(errorCode.getCode(), errorCode.getDescription());
    }
}
