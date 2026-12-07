package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.PenaltyRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 违约金记录数据访问层。
 * @author AlexWang
 */
@Mapper
public interface PenaltyRecordMapper extends BaseMapper<PenaltyRecord> {

    /**
     * 行级锁读违约金记录（支付违约金的并发控制点；SQL 见 PenaltyRecordMapper.xml）。
     *
     * <p>SELECT ... FOR UPDATE 必须在事务内执行：并发重复支付同一笔违约金时串行化，
     * 后到者锁行后读到"已支付"状态直接拒绝（409），从根上杜绝双重扣款；
     * 与归还流程互不冲突（归还只插入新违约金行，不锁既有行）。
     */
    PenaltyRecord selectByIdForUpdate(@Param("penaltyId") Long penaltyId);
}
