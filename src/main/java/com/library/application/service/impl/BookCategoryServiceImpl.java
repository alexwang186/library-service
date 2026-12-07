package com.library.application.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.mapper.BookCategoryMapper;
import com.library.application.model.entity.BookCategory;
import com.library.application.service.IBookCategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;


/**
 * 图书分类领域服务实现。
 *
 * @author AlexWang
 */
@Service
public class BookCategoryServiceImpl extends ServiceImpl<BookCategoryMapper, BookCategory> implements IBookCategoryService {


}
