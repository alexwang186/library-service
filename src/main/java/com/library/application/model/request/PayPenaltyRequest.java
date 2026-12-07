package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 支付违约金入参（接口全 POST 化新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class PayPenaltyRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 违约金记录编号
     */
    @ApiModelProperty(value = "违约金记录编号", required = true, example = "1")
    @NotNull(message = "违约金记录编号不能为空")
    private Long penaltyId;
}
