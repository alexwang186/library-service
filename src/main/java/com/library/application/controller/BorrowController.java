package com.library.application.controller;

import com.library.application.model.request.BorrowBookRequest;
import com.library.application.model.request.ReadContentRequest;
import com.library.application.model.request.ReturnBookRequest;
import com.library.application.model.response.BorrowRecordVO;
import com.library.application.model.response.ReadContentVO;
import com.library.application.model.response.ReturnBookVO;
import com.library.application.service.IBorrowRecordService;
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
 * 借阅管理 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/borrows")
@Api(tags = "借阅管理")
public class BorrowController {

    @Autowired
    private IBorrowRecordService borrowRecordService;

    /**
     * 借阅图书
     * 无需借书卡：凭登录 token/身份证件/借书卡识别借阅人；
     * 从钱包扣除押金并扣减库存；无未支付违约金方可借阅
     */
    @PostMapping("/create")
    @ApiOperation(value = "借阅图书", notes = "无需借书卡：凭登录 token/身份证件/借书卡识别借阅人；"
            + "从钱包扣除押金并扣减库存；无未支付违约金方可借阅")
    public CommonResponse<BorrowRecordVO> create(@Valid @RequestBody BorrowBookRequest request) {
        return CommonResponse.successWithData(borrowRecordService.borrow(request));
    }

    /**
     * 查看当前借阅的书籍（含逾期天数与预计违约金）
     */
    @PostMapping("/queryCurrent")
    @ApiOperation(value = "查看当前借阅", notes = "当前用户借阅中的图书列表（按借阅时间倒序，含逾期标记/逾期天数/预计违约金）；data 可为 null")
    public CommonResponse<List<BorrowRecordVO>> queryCurrent(@RequestBody CommonRequest<Void> request) {
        List<BorrowRecordVO> list = borrowRecordService.listCurrent();
        return CommonResponse.success(list, (long) list.size());
    }

    /**
     * 归还图书（押金制：按时退押金、逾期押金抵扣+差额退还+不足挂账）
     */
    @PostMapping("/return")
    @ApiOperation(value = "归还图书", notes = "置为已归还并回补库存；按时归还全额退押金，逾期按押金抵扣优先结算违约金；"
            + "支持登录/身份证件/借书卡三种身份办理（自助柜台与管理员可凭证件为读者办理）")
    public CommonResponse<ReturnBookVO> returnBook(@Valid @RequestBody ReturnBookRequest request) {
        return CommonResponse.successWithData(borrowRecordService.returnBook(request));
    }

    /**
     * 在线阅读（获取数字内容地址）
     */
    @PostMapping("/read")
    @ApiOperation(value = "在线阅读", notes = "借阅中且为本人记录时可获取数字内容地址")
    public CommonResponse<ReadContentVO> read(@Valid @RequestBody ReadContentRequest request) {
        return CommonResponse.successWithData(borrowRecordService.read(request.getBorrowId()));
    }


}
