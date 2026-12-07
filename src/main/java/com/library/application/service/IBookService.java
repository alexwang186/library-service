package com.library.application.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.library.application.model.entity.Book;
import com.library.application.model.request.BookPageRequest;
import com.library.application.model.request.BookSaveRequest;
import com.library.application.model.response.BookInternalVO;
import com.library.application.model.response.BookVO;
import com.library.infrastructure.web.domain.CommonResponse;

/**
 * 图书领域服务接口（新增图书管理 CRUD，参考 IQisTradeFlowService 写法）。
 *
 * @author AlexWang
 */
public interface IBookService extends IService<Book> {

    /**
     * 浏览书籍（分页 + 关键词 + 分类过滤，仅上架图书）。
     *
     * <p>调整：分页参数（pageNum/pageSize）上移到 CommonRequest 信封，随接口显式传入。
     */
    Page<BookVO> pageBooks(BookPageRequest request, long pageNum, long pageSize);

    /**
     * 查询书籍详情（Redis 缓存，仅上架图书）
     */
    BookVO getBookDetail(Long bookId);

    /**
     * 查询图书内部视图（供借阅服务调用：含 contentUrl，不缓存）
     */
    BookInternalVO getBookInternal(Long bookId);

    /**
     * 扣减库存（原子操作，并发安全）
     *
     * @return true-扣减成功；false-库存不足或图书已下架
     */
    boolean deductStock(Long bookId);

    /**
     * 回补库存（归还/借阅失败补偿场景）
     *
     * @return true-回补成功；false-已达库存上限（重复回补）
     */
    boolean restoreStock(Long bookId);

    /**
     * 新增图书（图书管理接口）
     *
     * @param request 图书入参（id 不传）
     * @param userId  操作人编号（登录校验后由控制器传入）
     */
    CommonResponse saveBook(BookSaveRequest request, String userId);

    /**
     * 修改图书（图书管理接口）
     *
     * @param request 图书入参（id 必传）
     * @param userId  操作人编号
     */
    CommonResponse updateBook(BookSaveRequest request, String userId);

    /**
     * 删除图书（图书管理接口；存在借阅中记录时拒绝删除）
     */
    CommonResponse deleteBook(Long id);
}
