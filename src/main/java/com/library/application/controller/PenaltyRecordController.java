package com.library.application.controller;

import com.library.application.model.request.PayPenaltyRequest;
import com.library.application.model.request.PenaltyQueryRequest;
import com.library.application.model.response.PenaltyRecordVO;
import com.library.application.service.IPenaltyRecordService;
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
import java.util.List;

/**
 * 违约金 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/penalties")
@Api(tags = "违约金")
public class PenaltyRecordController {

    @Autowired
    private IPenaltyRecordService penaltyService;

    /**
     * 查询我的违约金记录（可过滤仅未支付）
     */
    @PostMapping("/queryPage")
    @ApiOperation(value = "查询我的违约金", notes = "data.onlyUnpaid=true 仅查未支付（挂账）记录，默认查全部")
    public CommonResponse<List<PenaltyRecordVO>> queryPage(@Valid @RequestBody CommonRequest<PenaltyQueryRequest> request) {
        PenaltyQueryRequest query = request.getData();
        boolean onlyUnpaid = query != null && Boolean.TRUE.equals(query.getOnlyUnpaid());
        List<PenaltyRecordVO> list = penaltyService.listMine(onlyUnpaid);
        return CommonResponse.success(list, (long) list.size());
    }

    /**
     * 支付违约金（挂账结清入口；充值后调用）
     */
    @PostMapping("/pay")
    @ApiOperation(value = "支付违约金", notes = "从钱包扣除违约金金额并置为已支付；余额不足返回 409，请先充值")
    public CommonResponse<PenaltyRecordVO> pay(@Valid @RequestBody PayPenaltyRequest request) {
        return CommonResponse.successWithData(penaltyService.pay(request.getPenaltyId()));
    }


}
