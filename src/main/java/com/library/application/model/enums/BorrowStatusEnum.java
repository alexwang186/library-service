package com.library.application.model.enums;

/**
 * 借阅状态枚举。
 *
 * <p>状态机：借阅中(1) → 已归还(2)，单向流转，无中间态；
 * "逾期"不是存储状态而是计算属性（overdue = 借阅中 && now > due_time，见 DESIGN.md D7）。
 *
 * @author AlexWang
 */
public enum BorrowStatusEnum {

    /** 借阅中 */
    BORROWED(1, "借阅中"),

    /** 已归还 */
    RETURNED(2, "已归还");

    private final Integer code;

    private final String description;

    BorrowStatusEnum(Integer code, String description) {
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
     * 是否借阅中
     */
    public static boolean isBorrowed(Integer code) {
        return BORROWED.getCode().equals(code);
    }

    /**
     * 按编码取枚举（未知编码返回 null，调用方需容错）
     */
    public static BorrowStatusEnum of(Integer code) {
        for (BorrowStatusEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
