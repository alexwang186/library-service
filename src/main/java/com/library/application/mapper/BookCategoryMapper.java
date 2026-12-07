package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.BookCategory;
import org.apache.ibatis.annotations.Mapper;

/**
 * 图书分类数据访问层。
 * @author AlexWang
 */

@Mapper
public interface BookCategoryMapper extends BaseMapper<BookCategory> {


}
