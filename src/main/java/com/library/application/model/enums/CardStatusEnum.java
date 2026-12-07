package com.library.application.model.enums;

/**
 * 借书卡状态枚举。
 *
 * <p>状态机：正常(1) → 已注销(2)，单向流转；
 * 注销后用户可重新办卡（注销时 active_user_id 置 NULL，唯一索引不再占用）。
 *
 * @author AlexWang
 */
public enum CardStatusEnum {

    /** 正常 */
    NORMAL(1, "正常"),

    /** 已注销 */
    CANCELLED(2, "已注销");

    private final Integer code;

    private final String description;

    CardStatusEnum(Integer code, String description) {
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
    public static CardStatusEnum of(Integer code) {
        for (CardStatusEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
