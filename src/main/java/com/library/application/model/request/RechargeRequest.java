package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 钱包充值入参（新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class RechargeRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 充值金额（元，大于 0；上限由配置 library.payment.recharge-max 控制，服务层校验）
     */
    @ApiModelProperty(value = "充值金额（元）", required = true, example = "100.00")
    @NotNull(message = "充值金额不能为空")
    @DecimalMin(value = "0.01", message = "充值金额必须大于 0")
    private BigDecimal amount;
}
