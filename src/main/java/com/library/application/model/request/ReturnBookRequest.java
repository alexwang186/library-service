package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 归还图书入参（多身份识别扩展）。
 *
 * <p>操作者身份识别三选一（同 BorrowBookRequest，见 DESIGN.md D17）：
 * 登录用户（token）/ 身份证件（idCardNo + idCardName）/ 借书卡（cardNo）。
 * 归还时校验操作者与借阅记录归属一致（越权 403）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class ReturnBookRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 借阅记录编号
     */
    @ApiModelProperty(value = "借阅记录编号", required = true, example = "1")
    @NotNull(message = "借阅记录编号不能为空")
    private Long borrowId;

    /**
     * 归还人身份证号（自助柜台/管理员代办理时填写）
     */
    @ApiModelProperty(value = "归还人身份证号（自助柜台/管理员代办理时填写）")
    private String idCardNo;

    /**
     * 归还人姓名（与身份证号配对校验）
     */
    @ApiModelProperty(value = "归还人姓名（与身份证号配对校验）")
    private String idCardName;

    /**
     * 借书卡号（自助柜台/管理员代办理时填写）
     */
    @ApiModelProperty(value = "借书卡号（自助柜台/管理员代办理时填写）")
    private String cardNo;
}
