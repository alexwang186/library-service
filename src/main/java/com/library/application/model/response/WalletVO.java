package com.library.application.model.response;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 钱包出参视图对象（新增）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class WalletVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 钱包编号
     */
    @ApiModelProperty(value = "钱包编号")
    private Long id;

    /**
     * 用户编号
     */
    @ApiModelProperty(value = "用户编号")
    private Long userId;

    /**
     * 余额（元）
     */
    @ApiModelProperty(value = "余额（元）")
    private BigDecimal balance;
}
