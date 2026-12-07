package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.LibraryCard;
import org.apache.ibatis.annotations.Mapper;

/**
 * 借书卡数据访问层。
 * @author AlexWang
 */
@Mapper
public interface LibraryCardMapper extends BaseMapper<LibraryCard> {
}
