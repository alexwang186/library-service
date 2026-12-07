package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.PaymentRecord;
import org.apache.ibatis.annotations.Mapper;

/**
 * 支付流水数据访问层。
 * @author AlexWang
 */
@Mapper
public interface PaymentRecordMapper extends BaseMapper<PaymentRecord> {
}
