package com.library.application.model.enums;

/**
 * 支付流水类型枚举（新增支付域；借书费调整为押金制）。
 *
 * <p>流水类型覆盖全部资金变动场景：
 * 充值（用户主动充值）、办卡费（办卡时扣除）、押金收取（借书时扣除）、
 * 违约金（逾期归还扣除/押金抵扣）、退卡退款（注销卡时退回余额）、
 * 押金退还（还书时退还）。
 *
 * @author AlexWang
 */
public enum PaymentTypeEnum {

    /** 充值 */
    RECHARGE(1, "充值"),

    /** 办卡费 */
    CARD_FEE(2, "办卡费"),

    /** 押金收取（借书时扣除，还书时退还或抵扣逾期费） */
    DEPOSIT(3, "押金收取"),

    /** 违约金 */
    PENALTY(4, "违约金"),

    /** 退卡退款 */
    CARD_REFUND(5, "退卡退款"),

    /** 押金退还（还书时退还，逾期时先抵扣逾期费） */
    DEPOSIT_REFUND(6, "押金退还");

    private final Integer code;

    private final String description;

    PaymentTypeEnum(Integer code, String description) {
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
    public static PaymentTypeEnum of(Integer code) {
        for (PaymentTypeEnum item : values()) {
            if (item.getCode().equals(code)) {
                return item;
            }
        }
        return null;
    }
}
