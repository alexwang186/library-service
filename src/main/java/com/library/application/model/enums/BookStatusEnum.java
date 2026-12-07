package com.library.application.model.enums;

/**
 * 图书状态枚举。
 *
 * <p>枚举落库策略（见 DESIGN.md D3）：状态以 Integer 编码落库（与参考工程风格一致），
 * 枚举类提供语义映射，业务代码一律通过本枚举判断状态，禁止散落魔法数字。
 *
 * @author AlexWang
 */
public enum BookStatusEnum {

    /** 已下架 */
    OFF_SHELF(0, "已下架"),

    /** 已上架 */
    ON_SHELF(1, "已上架");

    private final Integer code;

    private final String description;

    BookStatusEnum(Integer code, String description) {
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
     * 是否上架状态
     */
    public static boolean isOnShelf(Integer code) {
        return ON_SHELF.getCode().equals(code);
    }
}
