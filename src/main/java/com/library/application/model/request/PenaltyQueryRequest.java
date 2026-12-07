package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 违约金查询入参（接口全 POST 化新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class PenaltyQueryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 是否仅查询未支付（挂账）记录；null/false 查全部
     */
    @ApiModelProperty(value = "是否仅查未支付（挂账）记录，默认 false 查全部", example = "true")
    private Boolean onlyUnpaid;
}
