package com.library.application.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.PaymentRecord;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.model.response.PaymentRecordVO;

import java.math.BigDecimal;
import java.util.List;

/**
 * 支付流水领域服务接口（新增）。
 *
 * @author AlexWang
 */
public interface IPaymentRecordService extends IService<PaymentRecord> {

    /**
     * 记录一条支付流水（只追加，不修改）。
     *
     * @param userId       用户编号
     * @param type         流水类型
     * @param direction    方向（入账/出账）
     * @param amount       金额（元，恒为正数）
     * @param balanceAfter 变动后余额快照
     * @param bizNo        关联业务单号
     * @param remark       备注（如"押金抵扣"，可为 null）
     */
    void record(Long userId, PaymentTypeEnum type, PaymentDirectionEnum direction,
                BigDecimal amount, BigDecimal balanceAfter, String bizNo, String remark);

    /**
     * 查询当前用户支付流水（按时间倒序分页）
     *
     * @param pageNum  页码（从 1 开始）
     * @param pageSize 每页条数（上限 100）
     */
    List<PaymentRecordVO> listMine(int pageNum, int pageSize);
}
