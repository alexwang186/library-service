package com.library.application.model.enums;

/**
 * 违约金状态枚举。
 *
 * <p>状态机：未支付(1) → 已支付(2)，单向流转。
 * 归还时若钱包余额不足，违约金以"未支付"状态挂账——归还照常成功，
 * 但结清前禁止再次借阅（见 DESIGN.md D12）。
 *
 * @author AlexWang
 */
public enum PenaltyStatusEnum {

    /** 未支付（挂账） */
    UNPAID(1, "未支付"),

    /** 已支付 */
    PAID(2, "已支付");

    private final Integer code;

    private final String description;

    PenaltyStatusEnum(Integer code, String description) {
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
    public static PenaltyStatusEnum of(Integer code) {
        for (PenaltyStatusEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
