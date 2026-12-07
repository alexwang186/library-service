package com.library.application.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.BorrowRecord;
import com.library.application.model.request.BorrowBookRequest;
import com.library.application.model.request.ReturnBookRequest;
import com.library.application.model.response.BorrowRecordVO;
import com.library.application.model.response.ReadContentVO;
import com.library.application.model.response.ReturnBookVO;

import java.util.List;

/**
 * 借阅记录领域服务接口。
 * @author AlexWang
 */
public interface IBorrowRecordService extends IService<BorrowRecord> {

    /**
     * 借阅图书：身份三选一（登录 token/身份证件/借书卡）识别借阅人，
     * 校验未结清违约金后，扣押金、扣减图书库存并生成借阅记录。
     */
    BorrowRecordVO borrow(BorrowBookRequest request);

    /**
     * 归还图书：置为已归还、回补库存；
     * 按时归还全额退押金；逾期归还按"押金抵扣优先、不足挂账"结算违约金并退还押金差额。
     */
    ReturnBookVO returnBook(ReturnBookRequest request);

    /**
     * 查看当前借阅：当前登录用户借阅中的图书列表（按借阅时间倒序）
     */
    List<BorrowRecordVO> listCurrent();

    /**
     * 在线阅读：校验"借阅中 + 本人"后返回数字内容地址
     */
    ReadContentVO read(Long borrowId);
}
