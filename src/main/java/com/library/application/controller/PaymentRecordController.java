package com.library.application.controller;

import com.library.application.model.response.PaymentRecordVO;
import com.library.application.service.IPaymentRecordService;
import com.library.infrastructure.web.domain.CommonRequest;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 支付流水 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/payments")
@Api(tags = "支付流水")
public class PaymentRecordController {

    @Autowired
    private IPaymentRecordService paymentRecordService;

    /**
     * 查询我的支付流水（按时间倒序分页）
     */
    @PostMapping("/queryPage")
    @ApiOperation(value = "查询我的支付流水", notes = "按交易时间倒序分页；分页参数在外层（pageNo/pageSize），data 可为 null")
    public CommonResponse<List<PaymentRecordVO>> queryPage(@RequestBody CommonRequest<Void> request) {
        List<PaymentRecordVO> list = paymentRecordService.listMine(request.getPageNo(), request.getPageSize());
        return CommonResponse.success(list, (long) list.size());
    }


}
