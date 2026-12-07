package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.LibraryUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 图书馆用户数据访问层（演示用，见 LibraryUser 类注释）。
 * @author AlexWang
 */
@Mapper
public interface LibraryUserMapper extends BaseMapper<LibraryUser> {

    /**
     * 行级锁读用户（借书与退卡互斥的并发控制点；SQL 见 LibraryUserMapper.xml）。
     *
     * <p>SELECT ... FOR UPDATE 必须在事务内执行：借书（borrow）与退卡（cancel）
     * 都先锁用户行——"退卡检查无借阅中 → 退款清零"窗口内并发借书被阻塞排队，
     * 防止借书押金刚扣入钱包就被退卡退款冲销；借书先提交则退卡锁行后能看到
     * 新借阅记录，退卡被正确拒绝。
     */
    LibraryUser selectByIdForUpdate(@Param("userId") Long userId);
}
