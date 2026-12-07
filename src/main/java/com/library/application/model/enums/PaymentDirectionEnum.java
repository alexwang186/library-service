package com.library.application.model.enums;

/**
 * 支付流水方向枚举。
 *
 * <p>金额一律存正数，方向列表达对钱包余额的影响：
 * 入账（充值、退卡退款）余额增加；出账（办卡费、押金、违约金）余额减少。
 * balance_after 记录变动后的余额快照，与方向配合可完整还原资金轨迹。
 *
 * @author AlexWang
 */
public enum PaymentDirectionEnum {

    /** 入账（余额增加） */
    IN(1, "入账"),

    /** 出账（余额减少） */
    OUT(2, "出账");

    private final Integer code;

    private final String description;

    PaymentDirectionEnum(Integer code, String description) {
        this.code = code;
        this.description = description;
    }

    public Integer getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    /**
     * 按编码取枚举（未知编码返回 null，调用方需容错）
     */
    public static PaymentDirectionEnum of(Integer code) {
        for (PaymentDirectionEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
