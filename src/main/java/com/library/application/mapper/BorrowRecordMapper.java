package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.BorrowRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 借阅记录数据访问层。
 * @author AlexWang
 */
@Mapper
public interface BorrowRecordMapper extends BaseMapper<BorrowRecord> {

    /**
     * 行级锁读借阅记录（在线阅读的并发控制点；SQL 见 BorrowRecordMapper.xml）。
     *
     * <p>SELECT ... FOR UPDATE 必须在事务内执行：与归还的带 status 条件 UPDATE 同行走锁互斥，
     * 在线阅读的"借阅中 + 本人"校验与并发归还之间不再有竞态窗口。
     */
    BorrowRecord selectByIdForUpdate(@Param("borrowId") Long borrowId);
}
