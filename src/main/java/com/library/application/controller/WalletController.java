package com.library.application.controller;

import com.library.application.model.request.RechargeRequest;
import com.library.application.model.response.WalletVO;
import com.library.application.service.IWalletService;
import com.library.infrastructure.web.domain.CommonRequest;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 钱包 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/wallet")
@Api(tags = "钱包")
public class WalletController {

    @Autowired
    private IWalletService walletService;

    /**
     * 充值（首次充值自动开户）
     */
    @PostMapping("/recharge")
    @ApiOperation(value = "钱包充值", notes = "充值金额大于 0，上限见配置 library.payment.recharge-max；首次充值自动开户")
    public CommonResponse<WalletVO> recharge(@Valid @RequestBody RechargeRequest request) {
        return CommonResponse.successWithData(walletService.recharge(request.getAmount()));
    }

    /**
     * 查询余额
     */
    @PostMapping("/detail")
    @ApiOperation(value = "查询钱包余额", notes = "未开户时返回余额 0；data 可为 null")
    public CommonResponse<WalletVO> detail(@RequestBody CommonRequest<Void> request) {
        return CommonResponse.successWithData(walletService.getWallet());
    }


}
