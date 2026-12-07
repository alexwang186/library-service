package com.library.application.model.response;

import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 在线阅读出参：借阅中可获取的数字内容地址。
 *
 * <p>内容授权边界（见 DESIGN.md 6.2）：contentUrl 不出现在公开图书接口，
 * 只能经"借阅中 + 本人"校验后的 read 接口返回。
 *
 * @author AlexWang
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReadContentVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 借阅记录编号
     */
    @ApiModelProperty(value = "借阅记录编号")
    private Long borrowId;

    /**
     * 图书编号
     */
    @ApiModelProperty(value = "图书编号")
    private Long bookId;

    /**
     * 图书书名
     */
    @ApiModelProperty(value = "图书书名")
    private String bookTitle;

    /**
     * 数字内容地址
     */
    @ApiModelProperty(value = "数字内容地址")
    private String contentUrl;
}
