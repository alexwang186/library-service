package com.library.application.service.impl;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.model.enums.PaymentDirectionEnum;
import com.library.application.model.enums.PaymentTypeEnum;
import com.library.application.support.UserContext;
import com.library.application.mapper.PaymentRecordMapper;
import com.library.application.model.entity.PaymentRecord;
import com.library.application.model.response.PaymentRecordVO;
import com.library.application.service.IPaymentRecordService;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 支付流水领域服务实现。
 *
 * <p>流水只追加、不修改（附录记录）：余额快照 + 方向 + 业务单号
 * 三者配合可完整还原任意时刻的钱包资金轨迹，支持对账与审计。
 *
 * @author AlexWang
 */
@Service
public class PaymentRecordServiceImpl extends ServiceImpl<PaymentRecordMapper, PaymentRecord> implements IPaymentRecordService {

    @Autowired
    private PaymentRecordMapper paymentRecordMapper;

    /**
     * 记录一条支付流水。随调用方事务提交（单体化：办卡/借阅/还书/充值均为本地事务，
     * 流水与业务数据同生共死，不存在 微服务场景的"业务成功流水丢失"补偿难题）。
     */
    @Override
    public void record(Long userId, PaymentTypeEnum type, PaymentDirectionEnum direction,
                       BigDecimal amount, BigDecimal balanceAfter, String bizNo, String remark) {
        // 流水只追加、不修改：余额快照 + 方向 + 业务单号可完整还原资金轨迹
        PaymentRecord record = new PaymentRecord()
                .setPaymentNo(generatePaymentNo())
                .setUserId(userId)
                .setType(type.getCode())
                .setDirection(direction.getCode())
                .setAmount(amount)
                .setBalanceAfter(balanceAfter)
                .setBizNo(bizNo);
        // remark 继承自 BaseEntity（非链式 setter），单独赋值
        record.setRemark(remark);
        paymentRecordMapper.insert(record);
    }

    /**
     * 查询当前用户支付流水（按时间倒序分页）
     */
    @Override
    public List<PaymentRecordVO> listMine(int pageNum, int pageSize) {
        Page<PaymentRecord> page = new Page<>(pageNum, pageSize);
        // 只查当前用户的流水，按创建时间倒序分页
        paymentRecordMapper.selectPage(page, Wrappers.<PaymentRecord>lambdaQuery()
                .eq(PaymentRecord::getUserId, UserContext.getUserId())
                .orderByDesc(PaymentRecord::getCreateTime));
        return page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 实体转出参 VO：补充分类枚举描述
     */
    private PaymentRecordVO toVO(PaymentRecord record) {
        PaymentRecordVO vo = new PaymentRecordVO();
        BeanUtils.copyProperties(record, vo);
        // 枚举转文字描述，未知值兜底
        PaymentTypeEnum type = PaymentTypeEnum.of(record.getType());
        PaymentDirectionEnum direction = PaymentDirectionEnum.of(record.getDirection());
        vo.setTypeDesc(type != null ? type.getDescription() : "未知");
        vo.setDirectionDesc(direction != null ? direction.getDescription() : "未知");
        return vo;
    }

    /**
     * 生成支付流水号：P + 时间戳（毫秒）+ 4 位随机数（payment_no 唯一索引兜底）
     */
    private String generatePaymentNo() {
        return "P" + DateUtil.format(new Date(), "yyyyMMddHHmmssSSS") + RandomUtil.randomNumbers(4);
    }
}
