package com.library.application.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.library.application.model.entity.BookCategory;
import com.library.application.model.response.CategoryVO;
import com.library.application.service.IBookCategoryService;
import com.library.infrastructure.web.domain.CommonRequest;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 图书分类 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/categories")
@Api(tags = "图书分类")
public class BookCategoryController {

    @Autowired
    private IBookCategoryService bookCategoryService;

    /**
     * 查询全部分类
     */
    @ApiOperation(value = "分页查询图书查询分类列表", notes = "分页查询图书查询分类列表")
    @PostMapping("/queryPage")
    public CommonResponse<List<CategoryVO>> queryPage(@RequestBody CommonRequest<CategoryVO> request) {
        CategoryVO searchReq = request.getData();
        LambdaQueryWrapper<BookCategory> wrapper = new LambdaQueryWrapper<>();
        if (request.getData() != null && searchReq != null) {
            if (searchReq.getId() != null) {
                wrapper.eq(BookCategory::getId,searchReq.getId());
            }
            if (StringUtils.hasText(searchReq.getName())) {
                wrapper.like(BookCategory::getName, searchReq.getName());
            }
            if (StringUtils.hasText(searchReq.getDescription())) {
                wrapper.like(BookCategory::getDescription, searchReq.getDescription());
            }
        }

        wrapper.orderByAsc(BookCategory::getId);
        Page<BookCategory> page = new Page<>(request.getPageNo(), request.getPageSize());
        Page<BookCategory> resultPage = bookCategoryService.page(page, wrapper);

        List<CategoryVO> responseList = resultPage.getRecords().stream().map(entity -> {
            CategoryVO response = new CategoryVO();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());

        return CommonResponse.success(responseList, resultPage.getTotal());
    }



}
