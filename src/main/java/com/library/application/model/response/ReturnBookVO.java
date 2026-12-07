package com.library.application.model.response;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 归还图书出参视图对象（新增；押金制扩展）。
 *
 * <p>归还结算可能同时产生三类资金变动，出参全部显式返回：
 * borrow 为归还后的借阅记录（含押金状态），penalty 为本次生成的违约金记录
 * （无逾期时为 null；押金抵扣后仍有欠费时以"未支付"状态挂账，见 DESIGN.md D12/D17），
 * depositRefund 为本次实际退还到钱包的押金金额（逾期时 = 押金 − 抵扣的逾期费）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class ReturnBookVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 归还后的借阅记录
     */
    @ApiModelProperty(value = "归还后的借阅记录")
    private BorrowRecordVO borrow;

    /**
     * 本次产生的违约金（无逾期时为 null）
     */
    @ApiModelProperty(value = "违约金记录（无逾期时为 null）")
    private PenaltyRecordVO penalty;

    /**
     * 本次实际退还的押金（元；逾期时 = 押金 − 抵扣的逾期费，可能为 0）
     */
    @ApiModelProperty(value = "实际退还押金（元）")
    private BigDecimal depositRefund;
}
