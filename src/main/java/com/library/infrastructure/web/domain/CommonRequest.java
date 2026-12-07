package com.library.infrastructure.web.domain;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import org.hibernate.validator.constraints.Range;

import javax.validation.constraints.Min;
import java.io.Serializable;

/**
 * 通用分页请求
 * @author AlexWang
 */
@Data
@ApiModel(value = "CommonRequest", description = "请求参数")
public class CommonRequest<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 页码
     */
    @Min(value = 1, message = "页码最小为 1")
    @ApiModelProperty(value = "页码")
    private int pageNo = 1;

    /**
     * 每页条数（默认 10，最大 100）
     */
    @Range(min = 0, max = 100, message = "每页数据在0-100")
    @ApiModelProperty(value = "每页条数")
    private int pageSize = 10;

    /**
     * 业务查询条件
     */
    @ApiModelProperty(value = "业务查询条件")
    private T data;

}
