package com.library.application.model.enums;

/**
 * 借阅押金状态枚举（押金制借阅新增）。
 *
 * <p>状态机：押金中(1) → 已结清(2)，单向流转。
 * 还书时押金必然一次性结清：按时还书全额退还；逾期还书部分/全部抵扣逾期费，
 * 剩余退还——无论哪种路径，押金都不再"押金中"（见 DESIGN.md D17）。
 *
 * @author AlexWang
 */
public enum BorrowDepositStatusEnum {

    /** 押金中（借阅未归还） */
    HELD(1, "押金中"),

    /** 已结清（退还或抵扣完毕） */
    SETTLED(2, "已结清");

    private final Integer code;

    private final String description;

    BorrowDepositStatusEnum(Integer code, String description) {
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
    public static BorrowDepositStatusEnum of(Integer code) {
        for (BorrowDepositStatusEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
