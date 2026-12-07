package com.library.application.model.request;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 借阅图书入参（押金制 + 多身份识别扩展）。
 *
 * <p>借阅人身份识别三选一（见 DESIGN.md D17）：
 * 1. 已登录用户：X-User 请求头携带 token，无需填写证件字段；
 * 2. 身份证件（自助柜台/管理员代办理）：idCardNo（+idCardName 校验）；
 * 3. 借书卡（自助柜台/管理员代办理）：cardNo。
 * 服务端优先按请求体中的证件信息识别，其次取登录用户。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BorrowBookRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号", required = true, example = "1")
    @NotNull(message = "图书编号不能为空")
    private Long bookId;

    /**
     * 借阅人身份证号（自助柜台/管理员代办理时填写；与系统登记信息匹配后识别用户）
     */
    @ApiModelProperty(value = "借阅人身份证号（自助柜台/管理员代办理时填写）")
    private String idCardNo;

    /**
     * 借阅人姓名（与身份证号配对校验，防证件号码误输）
     */
    @ApiModelProperty(value = "借阅人姓名（与身份证号配对校验）")
    private String idCardName;

    /**
     * 借书卡号（自助柜台/管理员代办理时填写；办卡用户凭卡识别）
     */
    @ApiModelProperty(value = "借书卡号（自助柜台/管理员代办理时填写）")
    private String cardNo;
}
