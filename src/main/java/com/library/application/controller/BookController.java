package com.library.application.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.library.application.model.request.BookDeleteRequest;
import com.library.application.model.request.BookDetailRequest;
import com.library.application.model.request.BookPageRequest;
import com.library.application.model.request.BookSaveRequest;
import com.library.application.model.response.BookVO;
import com.library.application.service.IBookService;
import com.library.application.support.UserContext;
import com.library.infrastructure.web.domain.CommonRequest;
import com.library.infrastructure.web.domain.CommonResponse;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 图书管理 前端控制器
 * @author AlexWang
 */
@RestController
@RequestMapping("/books")
@Api(tags = "图书管理")
public class BookController {

    @Autowired
    private IBookService bookService;

    /**
     * 浏览书籍：分页 + 关键词搜索 + 分类过滤（仅返回上架图书）
     */
    @PostMapping("/queryPage")
    @ApiOperation(value = "浏览书籍", notes = "分页浏览上架书籍，支持书名/作者/ISBN 关键词搜索与分类过滤；分页参数在外层，查询条件在 data")
    public CommonResponse<List<BookVO>> queryPage(@Valid @RequestBody CommonRequest<BookPageRequest> request) {
        Page<BookVO> page = bookService.pageBooks(request.getData(), request.getPageNo(), request.getPageSize());
        return CommonResponse.success(page.getRecords(), page.getTotal());
    }

    /**
     * 查询书籍详细资料
     */
    @PostMapping("/detail")
    @ApiOperation(value = "查询书籍详情", notes = "根据图书编号查询详情（含分类名称、库存信息）")
    public CommonResponse<BookVO> detail(@Valid @RequestBody BookDetailRequest request) {
        return CommonResponse.successWithData(bookService.getBookDetail(request.getBookId()));
    }

    /**
     * 新增图书（需登录；认证统一由 UserContextInterceptor 拦截，token 缺失/非法/过期统一 401，
     * 服务层从 UserContext 取用户编号，不再在控制器内手工解析 token）
     */
    @PostMapping("/create")
    @ApiOperation(value = "新增图书", notes = "新增图书（需登录）；校验库存合法性与 ISBN 唯一性")
    public CommonResponse create(@Valid @RequestBody BookSaveRequest request) {
        return bookService.saveBook(request, String.valueOf(UserContext.getUserId()));
    }

    /**
     * 修改图书（需登录；认证说明同 create）
     */
    @PostMapping("/update")
    @ApiOperation(value = "修改图书", notes = "修改图书（需登录）；id 必传，修改成功后驱逐详情缓存")
    public CommonResponse update(@Valid @RequestBody BookSaveRequest request) {
        if (request == null || request.getId() == null || request.getId().longValue() == 0) {
            return CommonResponse.error("id为必传字段，不能为空");
        }
        return bookService.updateBook(request, String.valueOf(UserContext.getUserId()));
    }

    /**
     * 删除图书（需登录；认证说明同 create）
     */
    @PostMapping("/delete")
    @ApiOperation(value = "删除图书", notes = "删除图书（需登录）；存在借阅中记录的图书拒绝删除")
    public CommonResponse delete(@Valid @RequestBody BookDeleteRequest request) {
        if (request == null || request.getId() == null || request.getId().longValue() == 0) {
            return CommonResponse.error("id为必传字段，不能为空");
        }
        return bookService.deleteBook(request.getId());
    }

}
