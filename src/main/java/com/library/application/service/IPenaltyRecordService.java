package com.library.application.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.PenaltyRecord;
import com.library.application.model.response.PenaltyRecordVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 违约金领域服务接口
 *
 * @author AlexWang
 */
public interface IPenaltyRecordService extends IService<PenaltyRecord> {

    /**
     * 是否还有未支付的违约金（借阅/办卡前置校验）
     */
    boolean hasUnpaid(Long userId);

    /**
     * 生成违约金记录并结算（归还逾期图书时调用，押金制）。
     *
     * <p>结算顺序（见 DESIGN.md D17）：押金抵扣优先（depositOffset，已由借阅服务从押金中扣除），
     * 剩余部分尝试从钱包扣款——全部结清则记录置为已支付；
     * 钱包余额不足则剩余部分以"未支付"状态挂账，归还流程不受影响，但结清前禁止再次借阅（D12）。
     *
     * @param borrowId      关联借阅记录编号
     * @param userId        用户编号
     * @param bookId        图书编号（快照）
     * @param bookTitle     图书书名（快照）
     * @param overdueDays   逾期天数
     * @param amount        违约金金额（元 = 逾期天数 × 日费率）
     * @param depositOffset 押金抵扣金额（元；= min(押金,amount)，为 0 表示无押金可抵扣）
     */
    PenaltyRecordVO createAndSettle(Long borrowId, Long userId, Long bookId, String bookTitle,
                                    int overdueDays, BigDecimal amount, BigDecimal depositOffset);

    /**
     * 支付违约金（挂账剩余部分的主动结清入口，仅扣"违约金金额 − 已付/已抵扣金额"）。
     * 余额不足时抛出 409 业务异常。
     */
    PenaltyRecordVO pay(Long penaltyId);

    /**
     * 查询当前用户的违约金记录（按生成时间倒序）
     *
     * @param onlyUnpaid true 仅查未支付（挂账），false 查全部
     */
    List<PenaltyRecordVO> listMine(boolean onlyUnpaid);
}
