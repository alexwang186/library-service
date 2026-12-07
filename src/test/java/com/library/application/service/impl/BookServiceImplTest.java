package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.library.application.mapper.BookCategoryMapper;
import com.library.application.mapper.BookMapper;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.model.entity.Book;
import com.library.application.model.entity.BookCategory;
import com.library.application.model.enums.BookStatusEnum;
import com.library.application.model.request.BookPageRequest;
import com.library.application.model.request.BookSaveRequest;
import com.library.application.model.response.BookVO;
import com.library.infrastructure.common.constant.Constants;
import com.library.infrastructure.web.domain.CommonResponse;
import com.library.infrastructure.web.exception.ErrorCode;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 图书服务单元测试（浏览查询 LambdaQueryWrapper 组装；图书管理 CRUD；
 * 并发优化：新增/修改/删除改为 FOR UPDATE 锁行 + 唯一索引冲突转译）。
 *
 * <p>覆盖关键路径：书名模糊查询 / 分类过滤 / 仅上架过滤 / 实体页→VO 页映射 /
 * 新增图书成功 / 库存非法拦截 / ISBN 预检查拦截 / ISBN 并发重复录入（唯一索引兜底转译） /
 * 修改图书不存在拦截 / 修改图书总副本数低于借出中数量拦截 / 修改图书 ISBN 撞号拦截 / 修改成功 /
 * 删除有借阅中记录拦截 / 删除成功。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class BookServiceImplTest {

    @Mock
    private BookMapper bookMapper;

    @Mock
    private BookCategoryMapper bookCategoryMapper;

    @Mock
    private BorrowRecordMapper borrowRecordMapper;

    @InjectMocks
    private BookServiceImpl service;

    @BeforeAll
    static void initMybatisPlus() {
        // 纯单元测试需手工装载 MP 实体元信息（lambda 列映射缓存），
        // 否则 LambdaQueryWrapper 无法解析列名（生产环境由 MP 启动流程自动完成）
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Book.class);
    }

    @BeforeEach
    void setUpBaseMapper() {
        // MP ServiceImpl 的 baseMapper 声明在父类，@InjectMocks 不会注入父类字段；
        // 手工装配后 this.save/getById/updateById/removeById 才能走 mock
        ReflectionTestUtils.setField(service, "baseMapper", bookMapper);
    }

    /**
     * 构造图书实体
     */
    private Book mockBook(Long id, String title, Long categoryId) {
        return new Book()
                .setId(id)
                .setTitle(title)
                .setAuthor("作者" + id)
                .setStatus(BookStatusEnum.ON_SHELF.getCode())
                .setCategoryId(categoryId)
                .setTotalCopies(3)
                .setAvailableCopies(3);
    }

    /**
     * 构造分页结果
     */
    private Page<Book> mockPage(List<Book> records) {
        Page<Book> page = new Page<>(1, 10, records.size());
        page.setRecords(records);
        return page;
    }

    @Test
    @DisplayName("书名模糊查询：keyword 组装 LIKE title 条件，分类名称批量装载")
    void pageBooksByTitleKeyword() {
        // given：查询"Java"命中 2 本书，分类 1 批量装载
        Book book1 = mockBook(1L, "Java编程思想", 1L);
        Book book2 = mockBook(2L, "深入理解Java虚拟机", 1L);
        when(bookMapper.selectPage(any(Page.class), any(Wrapper.class)))
                .thenReturn(mockPage(Arrays.asList(book1, book2)));
        when(bookCategoryMapper.selectBatchIds(Arrays.asList(1L)))
                .thenReturn(java.util.Collections.singletonList(
                        new BookCategory().setId(1L).setName("计算机")));

        // when
        Page<BookVO> result = service.pageBooks(new BookPageRequest().setKeyword("Java"), 1, 10);

        // then：映射结果正确、分类名称已装载
        assertEquals(2, result.getRecords().size());
        assertEquals("Java编程思想", result.getRecords().get(0).getTitle());
        assertEquals("计算机", result.getRecords().get(0).getCategoryName());

        // 验证 LambdaQueryWrapper 组装：书名模糊匹配 + 仅上架过滤
        ArgumentCaptor<Wrapper<Book>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(bookMapper).selectPage(any(Page.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("LIKE"), "应包含书名模糊匹配条件，实际: " + sqlSegment);
        assertTrue(sqlSegment.contains("title"), "模糊匹配应作用于 title 列，实际: " + sqlSegment);
        assertTrue(sqlSegment.contains("status"), "应包含上架过滤条件，实际: " + sqlSegment);
    }

    @Test
    @DisplayName("分类过滤：categoryId 非空时组装精确匹配条件，不查分类表")
    void pageBooksByCategory() {
        // given：按分类 2 过滤命中 1 本（无关键词）
        Book book = mockBook(4L, "活着", 2L);
        when(bookMapper.selectPage(any(Page.class), any(Wrapper.class)))
                .thenReturn(mockPage(java.util.Collections.singletonList(book)));
        when(bookCategoryMapper.selectBatchIds(java.util.Collections.singletonList(2L)))
                .thenReturn(java.util.Collections.singletonList(
                        new BookCategory().setId(2L).setName("文学")));

        // when
        Page<BookVO> result = service.pageBooks(new BookPageRequest().setCategoryId(2L), 1, 10);

        // then
        assertEquals(1, result.getRecords().size());
        assertEquals("文学", result.getRecords().get(0).getCategoryName());

        ArgumentCaptor<Wrapper<Book>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(bookMapper).selectPage(any(Page.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("category_id"), "应包含分类过滤条件，实际: " + sqlSegment);
    }

    @Test
    @DisplayName("无任何过滤条件：只保留上架过滤，结果为空时不批量查分类")
    void pageBooksWithoutFilter() {
        // given：无关键词、无分类 → 空结果
        when(bookMapper.selectPage(any(Page.class), any(Wrapper.class)))
                .thenReturn(mockPage(java.util.Collections.emptyList()));

        // when
        Page<BookVO> result = service.pageBooks(new BookPageRequest(), 1, 10);

        // then：空页返回，不触发分类批量查询（避免无效查询）
        assertEquals(0, result.getRecords().size());
        verify(bookCategoryMapper, never()).selectBatchIds(any());

        ArgumentCaptor<Wrapper<Book>> wrapperCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(bookMapper).selectPage(any(Page.class), wrapperCaptor.capture());
        assertTrue(wrapperCaptor.getValue().getSqlSegment().contains("status"));
    }

    @Test
    @DisplayName("图书无分类：分类名称保持 null，不调用批量查询")
    void pageBooksWithNullCategory() {
        // given：图书未设置分类（categoryId=null）
        Book book = mockBook(1L, "Java编程思想", null);
        when(bookMapper.selectPage(any(Page.class), any(Wrapper.class)))
                .thenReturn(mockPage(java.util.Collections.singletonList(book)));

        // when
        Page<BookVO> result = service.pageBooks(new BookPageRequest(), 1, 10);

        // then
        assertNull(result.getRecords().get(0).getCategoryName());
        verify(bookCategoryMapper, never()).selectBatchIds(any());
    }

    @Test
    @DisplayName("新增图书成功：缺省值补齐（可借=总副本、上架）并落库")
    void saveBookSuccess() {
        // given：无 ISBN、库存合法、插入成功
        when(bookMapper.insert(any(Book.class))).thenAnswer(invocation -> {
            invocation.<Book>getArgument(0).setId(13L);
            return 1;
        });

        // when：只传书名/作者/总副本数
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setTotalCopies(3), "1004");

        // then：成功，缺省补齐为 可借=3、状态=上架，操作人落库
        assertEquals(Constants.RESPONSE_SUCCESS_CODE, response.getCode());
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookMapper).insert(captor.capture());
        assertEquals(3, captor.getValue().getAvailableCopies());
        assertEquals(BookStatusEnum.ON_SHELF.getCode(), captor.getValue().getStatus());
        assertEquals("1004", captor.getValue().getCreateBy());
    }

    @Test
    @DisplayName("新增图书：可借副本数大于总副本数被拦截（库存不变量）")
    void saveBookStockInvalid() {
        // when：可借 5 > 总 3
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setTotalCopies(3).setAvailableCopies(5), "1004");

        // then：不落库
        assertEquals("可借副本数不能大于总副本数", response.getMsg());
        verify(bookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新增图书：总副本数为 0 被拦截（库存下限，不落库）")
    void saveBookTotalCopiesBelowOne() {
        // when：总副本数 0（会造出永远不可借的脏数据）
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setTotalCopies(0), "1004");

        // then
        assertEquals(ErrorCode.BAD_REQUEST.getCode(), response.getCode());
        assertEquals("总副本数必须大于 0", response.getMsg());
        verify(bookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新增图书：可借副本数为负数被拦截（库存下限，不落库）")
    void saveBookAvailableCopiesNegative() {
        // when：可借副本数 -1
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setTotalCopies(3).setAvailableCopies(-1), "1004");

        // then
        assertEquals(ErrorCode.BAD_REQUEST.getCode(), response.getCode());
        assertEquals("可借副本数不能为负数", response.getMsg());
        verify(bookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("修改图书：总副本数调到 0 被拦截（库存下限）")
    void updateBookTotalCopiesBelowOne() {
        // given：锁行读到库存 3/3 的图书
        when(bookMapper.selectByIdForUpdate(1L)).thenReturn(mockBook(1L, "Java编程思想", 1L));

        // when
        CommonResponse response = service.updateBook(new BookSaveRequest()
                .setId(1L).setTitle("Java编程思想").setAuthor("Bruce Eckel").setTotalCopies(0), "1004");

        // then
        assertEquals(ErrorCode.BAD_REQUEST.getCode(), response.getCode());
        assertEquals("总副本数必须大于 0", response.getMsg());
        verify(bookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("新增图书：ISBN 重复被拦截")
    void saveBookIsbnDuplicate() {
        // given：同 ISBN 已有记录
        when(bookMapper.selectCount(any())).thenReturn(1L);

        // when
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setIsbn("9787111213826"), "1004");

        // then
        assertEquals("该 ISBN 已存在，请勿重复录入", response.getMsg());
        verify(bookMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新增图书：并发重复录入同一 ISBN 由唯一索引兜底并转译为 409")
    void saveBookIsbnDuplicateAtDb() {
        // given：预检查通过（0 条），但插入时另一并发请求已占用 ISBN（唯一索引冲突）
        when(bookMapper.selectCount(any())).thenReturn(0L);
        when(bookMapper.insert(any(Book.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry '9787111213826' for key 'book.uk_isbn'"));

        // when
        CommonResponse response = service.saveBook(new BookSaveRequest()
                .setTitle("新书").setAuthor("作者").setIsbn("9787111213826"), "1004");

        // then：转译为业务语义 409，而非 500 系统错误
        assertEquals(ErrorCode.CONFLICT.getCode(), response.getCode());
        assertEquals("该 ISBN 已存在，请勿重复录入", response.getMsg());
    }

    @Test
    @DisplayName("修改图书：数据不存在时拦截")
    void updateBookNotFound() {
        // given：id 对应图书不存在（锁行读返回 null）
        when(bookMapper.selectByIdForUpdate(99L)).thenReturn(null);

        // when
        CommonResponse response = service.updateBook(new BookSaveRequest()
                .setId(99L).setTitle("新书").setAuthor("作者"), "1004");

        // then
        assertEquals(ErrorCode.NOT_FOUND.getCode(), response.getCode());
        assertEquals("该图书数据不存在，请检查入参中的id是否正确", response.getMsg());
        verify(bookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改图书：总副本数调到低于当前借出中数量时拦截（归还无法回补库存）")
    void updateBookTotalBelowActiveBorrows() {
        // given：库存 3/1（借出中 2 本），请求把总副本数调为 1
        Book book = mockBook(1L, "Java编程思想", 1L).setAvailableCopies(1);
        when(bookMapper.selectByIdForUpdate(1L)).thenReturn(book);
        when(borrowRecordMapper.selectCount(any())).thenReturn(2L);

        // when
        CommonResponse response = service.updateBook(new BookSaveRequest()
                .setId(1L).setTitle("Java编程思想").setAuthor("Bruce Eckel").setTotalCopies(1), "1004");

        // then
        assertEquals(ErrorCode.CONFLICT.getCode(), response.getCode());
        assertTrue(response.getMsg().contains("总副本数不能小于当前借出中数量"));
        verify(bookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改图书：ISBN 与其他图书撞号时拦截（排除自身）")
    void updateBookIsbnConflict() {
        // given：id=1 的图书存在，但 ISBN 已被其他图书占用
        when(bookMapper.selectByIdForUpdate(1L)).thenReturn(mockBook(1L, "Java编程思想", 1L));
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookMapper.selectCount(any())).thenReturn(1L);

        // when
        CommonResponse response = service.updateBook(new BookSaveRequest()
                .setId(1L).setTitle("Java编程思想").setAuthor("Bruce Eckel").setIsbn("9787111421900"), "1004");

        // then
        assertEquals(ErrorCode.CONFLICT.getCode(), response.getCode());
        assertEquals("该 ISBN 已存在，请勿重复录入", response.getMsg());
        verify(bookMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("修改图书成功：锁行读 + 合并校验通过后更新（ISBN 为自身不拦截）")
    void updateBookSuccess() {
        // given：图书存在、无借阅中、ISBN 查重仅命中自身（被排除）、更新成功
        when(bookMapper.selectByIdForUpdate(1L))
                .thenReturn(mockBook(1L, "Java编程思想", 1L).setIsbn("9787111213826"));
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookMapper.selectCount(any())).thenReturn(0L);
        when(bookMapper.updateById(any(Book.class))).thenReturn(1);

        // when
        CommonResponse response = service.updateBook(new BookSaveRequest()
                .setId(1L).setTitle("Java编程思想（第4版）").setAuthor("Bruce Eckel")
                .setIsbn("9787111213826"), "1004");

        // then
        assertEquals(Constants.RESPONSE_SUCCESS_CODE, response.getCode());
        ArgumentCaptor<Book> captor = ArgumentCaptor.forClass(Book.class);
        verify(bookMapper).updateById(captor.capture());
        assertEquals("Java编程思想（第4版）", captor.getValue().getTitle());
        assertEquals("1004", captor.getValue().getUpdateBy());
    }

    @Test
    @DisplayName("删除图书：存在借阅中记录时拒绝删除")
    void deleteBookWithActiveBorrow() {
        // given：图书存在但有 1 条借阅中记录（锁行读）
        when(bookMapper.selectByIdForUpdate(1L)).thenReturn(mockBook(1L, "Java编程思想", 1L));
        when(borrowRecordMapper.selectCount(any())).thenReturn(1L);

        // when
        CommonResponse response = service.deleteBook(1L);

        // then
        assertEquals(ErrorCode.CONFLICT.getCode(), response.getCode());
        assertEquals("该图书存在借阅中的记录，无法删除", response.getMsg());
        verify(bookMapper, never()).deleteById(any());
    }

    @Test
    @DisplayName("删除图书成功：无借阅中记录时删除")
    void deleteBookSuccess() {
        // given：图书存在、无借阅中记录、删除成功
        when(bookMapper.selectByIdForUpdate(1L)).thenReturn(mockBook(1L, "Java编程思想", 1L));
        when(borrowRecordMapper.selectCount(any())).thenReturn(0L);
        when(bookMapper.deleteById(1L)).thenReturn(1);

        // when
        CommonResponse response = service.deleteBook(1L);

        // then
        assertEquals(Constants.RESPONSE_SUCCESS_CODE, response.getCode());
        verify(bookMapper).deleteById(1L);
    }
}
