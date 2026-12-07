package com.library.application.controller;

import com.library.application.model.response.CancelCardVO;
import com.library.application.model.response.LibraryCardVO;
import com.library.application.service.ILibraryCardService;
import com.library.infrastructure.web.domain.CommonRequest;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 借书卡 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/cards")
@Api(tags = "借书卡")
public class LibraryCardController {

    @Autowired
    private ILibraryCardService cardService;

    /**
     * 办借书卡（扣办卡费，配置项 library.payment.card-fee）
     */
    @PostMapping("/create")
    @ApiOperation(value = "办借书卡", notes = "从钱包扣除办卡费后发卡；一人一卡，重复办理被拦截；data 可为 null")
    public CommonResponse<LibraryCardVO> create(@RequestBody CommonRequest<Void> request) {
        return CommonResponse.successWithData(cardService.apply());
    }

    /**
     * 查询我的借书卡（未办卡返回 null）
     */
    @PostMapping("/detail")
    @ApiOperation(value = "查询我的借书卡", notes = "未办卡时 data 为 null；data 可为 null")
    public CommonResponse<LibraryCardVO> detail(@RequestBody CommonRequest<Void> request) {
        return CommonResponse.successWithData(cardService.getCard());
    }

    /**
     * 退卡退钱（需无借阅中图书、无未支付违约金）
     */
    @PostMapping("/cancel")
    @ApiOperation(value = "退卡退钱", notes = "校验无借阅中图书与未支付违约金后注销借书卡，钱包余额全额退回；data 可为 null")
    public CommonResponse<CancelCardVO> cancel(@RequestBody CommonRequest<Void> request) {
        return CommonResponse.successWithData(cardService.cancel());
    }


}
