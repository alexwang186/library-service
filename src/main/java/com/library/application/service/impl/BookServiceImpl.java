package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.library.application.mapper.BookCategoryMapper;
import com.library.application.mapper.BookMapper;
import com.library.application.mapper.BorrowRecordMapper;
import com.library.application.model.entity.Book;
import com.library.application.model.entity.BookCategory;
import com.library.application.model.entity.BorrowRecord;
import com.library.application.model.enums.BookStatusEnum;
import com.library.application.model.enums.BorrowStatusEnum;
import com.library.application.model.request.BookPageRequest;
import com.library.application.model.request.BookSaveRequest;
import com.library.application.model.response.BookInternalVO;
import com.library.application.model.response.BookVO;
import com.library.application.service.IBookService;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.common.utils.StringUtils;
import com.library.infrastructure.web.domain.CommonResponse;
import com.library.infrastructure.web.exception.ErrorCode;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 图书领域服务实现。
 *
 * <p>浏览查询实现说明：查询条件在 serviceImpl 层直接用 LambdaQueryWrapper 组装
 * （不再使用 XML 自定义 SQL）——书名模糊查询为核心需求（keyword 同时匹配书名/作者/ISBN，
 * 书名优先），分类过滤、仅上架过滤、排序均为链式条件；
 * 分页由 MP 分页插件基于 Page 入参自动完成。
 *
 * <p>缓存策略（见 DESIGN.md D8）：
 * - 详情接口 @Cacheable 缓存 30 分钟（读多写少）；
 * - 库存扣减/回补 @CacheEvict 精确驱逐对应详情缓存，避免展示陈旧的可借数；
 * - 内部视图不缓存（借阅强依赖新鲜度）。
 *
 * @author AlexWang
 */
@Service
public class BookServiceImpl extends ServiceImpl<BookMapper, Book> implements IBookService {

    @Autowired
    private BookMapper bookMapper;

    @Autowired
    private BookCategoryMapper bookCategoryMapper;

    @Autowired
    private BorrowRecordMapper borrowRecordMapper;

    /**
     * 浏览书籍：LambdaQueryWrapper 组装查询条件。
     *
     * <p>条件组装：
     * 1. 仅返回上架图书（读者视角不感知下架，见 DESIGN.md H7）；
     * 2. 书名模糊查询：keyword 非空时按书名/作者/ISBN 模糊匹配（LIKE %keyword%，书名优先）；
     * 3. 分类过滤：categoryId 非空时精确匹配；
     * 4. 按编号倒序（新书优先）。
     */
    @Override
    public Page<BookVO> pageBooks(BookPageRequest request, long pageNum, long pageSize) {
        // 分页参数兜底：防御绕过校验或直接服务间调用的非法入参（读者浏览场景容忍度高，静默截断）
        if (pageNum < 1) {
            pageNum = 1;
        }
        if (pageSize < 1) {
            pageSize = 10;
        }
        if (pageSize > 100) {
            pageSize = 100;
        }

        // 组装查询条件：仅上架 + 分类过滤（非空才生效）+ 新书优先
        LambdaQueryWrapper<Book> wrapper = Wrappers.<Book>lambdaQuery()
                .eq(Book::getStatus, BookStatusEnum.ON_SHELF.getCode())
                .eq(request.getCategoryId() != null, Book::getCategoryId, request.getCategoryId())
                .orderByDesc(Book::getId);
        // 关键词模糊匹配：书名/作者/ISBN 三路 OR（书名优先）
        if (StringUtils.isNotBlank(request.getKeyword())) {
            String keyword = request.getKeyword().trim();
            wrapper.and(w -> w.like(Book::getTitle, keyword)
                    .or().like(Book::getAuthor, keyword)
                    .or().like(Book::getIsbn, keyword));
        }
        Page<Book> entityPage = bookMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);

        // 实体页 → VO 页；分类名称批量装载（一次 IN 查询，避免逐行 N+1）
        Map<Long, String> categoryNames = loadCategoryNames(entityPage.getRecords());
        Page<BookVO> voPage = new Page<>(entityPage.getCurrent(), entityPage.getSize(), entityPage.getTotal());
        voPage.setRecords(entityPage.getRecords().stream()
                .map(book -> toVO(book, categoryNames.get(book.getCategoryId())))
                .collect(Collectors.toList()));
        return voPage;
    }

    @Override
    @Cacheable(cacheNames = "book:detail", key = "#bookId")
    public BookVO getBookDetail(Long bookId) {
        // 详情由 @Cacheable 缓存 30 分钟；未命中时查库
        Book book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "图书不存在");
        }
        // 读者视角：下架图书等同不存在（404）
        if (!BookStatusEnum.isOnShelf(book.getStatus())) {
            throw new CustomException(ErrorCode.NOT_FOUND, "图书已下架");
        }
        BookVO vo = new BookVO();
        BeanUtils.copyProperties(book, vo);
        fillCategoryName(vo);
        return vo;
    }

    @Override
    public BookInternalVO getBookInternal(Long bookId) {
        // 借阅域内部视图不缓存：库存强依赖新鲜度
        Book book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new CustomException(ErrorCode.NOT_FOUND, "图书不存在");
        }
        BookInternalVO vo = new BookInternalVO();
        BeanUtils.copyProperties(book, vo);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "book:detail", key = "#bookId")
    public boolean deductStock(Long bookId) {
        // 原子 UPDATE：并发下同一本书的扣减由行锁串行化，库存永不为负（不变量 I1）
        return bookMapper.deductStock(bookId) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "book:detail", key = "#bookId")
    public boolean restoreStock(Long bookId) {
        // 原子回补：带 available < total 上限条件，防止重复回补超发
        return bookMapper.restoreStock(bookId) > 0;
    }

    /**
     * 新增图书（图书管理接口，参考 QisTradeFlowServiceImpl.saveTradeFlow 写法）。
     *
     * <p>校验规则：
     * 1. 库存合法性（不变量 I1）：可借副本数不能大于总副本数，且总副本数 ≥ 1、可借副本数 ≥ 0
     *    （防止录入 0/负数库存造成图书永远不可借的脏数据）；
     * 2. ISBN 唯一性：预检查给出友好提示，并发下由数据库唯一索引 uk_isbn 兜底——
     *    并发两个请求同时录入同一 ISBN 时，预检查双双通过、后插入者触发唯一索引冲突，
     *    在此捕获转译为 409 业务提示（而非 500 系统错误）；
     * 3. 可借副本数缺省 = 总副本数（新书上架默认全量可借），状态缺省 = 上架。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommonResponse saveBook(BookSaveRequest request, String userId) {
        // 先校验各字段取值范围，再校验字段间相对关系（保证报错信息最贴合实际非法字段）
        if (request.getTotalCopies() != null && request.getTotalCopies() < 1) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "总副本数必须大于 0");
        }
        if (request.getAvailableCopies() != null && request.getAvailableCopies() < 0) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "可借副本数不能为负数");
        }
        if (request.getTotalCopies() != null && request.getAvailableCopies() != null
                && request.getAvailableCopies() > request.getTotalCopies()) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "可借副本数不能大于总副本数");
        }
        // ISBN 预检查：友好提示；并发下的最终防线是唯一索引 uk_isbn（下方 catch 转译）
        if (StringUtils.isNotBlank(request.getIsbn())) {
            Long isbnCount = bookMapper.selectCount(Wrappers.<Book>lambdaQuery()
                    .eq(Book::getIsbn, request.getIsbn()));
            if (isbnCount != null && isbnCount > 0) {
                return CommonResponse.error(ErrorCode.CONFLICT.getCode(), "该 ISBN 已存在，请勿重复录入");
            }
        }

        Book entity = new Book();
        BeanUtils.copyProperties(request, entity);
        // 缺省补齐：可借副本=总副本、状态=上架；操作人落库
        if (entity.getTotalCopies() == null) {
            entity.setTotalCopies(1);
        }
        if (entity.getAvailableCopies() == null) {
            entity.setAvailableCopies(entity.getTotalCopies());
        }
        if (entity.getStatus() == null) {
            entity.setStatus(BookStatusEnum.ON_SHELF.getCode());
        }
        entity.setCreateBy(userId);

        try {
            boolean result = this.save(entity);
            return result ? CommonResponse.success("新增成功") : CommonResponse.error("新增失败");
        } catch (DuplicateKeyException e) {
            // 唯一索引兜底的并发重复录入：预检查双双通过后，后插入者在此转译为业务语义错误
            return CommonResponse.error(ErrorCode.CONFLICT.getCode(), "该 ISBN 已存在，请勿重复录入");
        }
    }

    /**
     * 修改图书（图书管理接口，参考 QisTradeFlowServiceImpl.updateTradeFlow 写法）。
     *
     * <p><b>并发控制（SELECT ... FOR UPDATE 行级锁，见 BookMapper.selectByIdForUpdate）</b>：
     * 1. 锁行读最新值——两个管理员并发修改同一本书时串行执行，
     *    后提交者基于前提交者之后的最新值修改，杜绝丢失更新；
     * 2. 行锁与借阅扣减（deductStock）/归还回补（restoreStock）的 UPDATE 行锁互斥，
     *    "检查借出中数量 → 修改库存"窗口内并发借阅被阻塞排队，库存不变量不被破坏。
     *
     * <p>校验规则：
     * 1. 库存合法性（不变量 I1）：合并请求值与库中值后校验 可借 <= 总副本，
     *    且总副本数 ≥ 1、可借副本数 ≥ 0（防止修改出 0/负数库存的脏数据）；
     * 2. 总副本数 >= 当前借出中数量：否则归还时 restoreStock（available < total 上限）无法回补，
     *    用户将无法归还图书（锁行后统计，与并发借阅互斥，结果准确）；
     * 3. ISBN 唯一性（排除自身）：预检查 + 唯一索引 uk_isbn 冲突转译 409（并发兜底）；
     * 4. 更新成功后驱逐对应详情缓存（@CacheEvict）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "book:detail", key = "#request.id")
    public CommonResponse updateBook(BookSaveRequest request, String userId) {
        // 锁行读（必须在事务内）：与并发修改/借阅/归还互斥，读到的是最新提交值
        Book entity = bookMapper.selectByIdForUpdate(request.getId());
        if (entity == null) {
            return CommonResponse.error(ErrorCode.NOT_FOUND.getCode(), "该图书数据不存在，请检查入参中的id是否正确");
        }

        // 合并请求值与库中值后校验库存不变量（单独传一个字段时按库中值补齐）
        Integer newTotal = request.getTotalCopies() != null ? request.getTotalCopies() : entity.getTotalCopies();
        Integer newAvailable = request.getAvailableCopies() != null ? request.getAvailableCopies() : entity.getAvailableCopies();
        if (newTotal == null) {
            newTotal = 1;
        }
        if (newAvailable == null) {
            newAvailable = newTotal;
        }
        // 先校验各字段取值范围，再校验字段间相对关系（保证报错信息最贴合实际非法字段）
        if (newTotal < 1) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "总副本数必须大于 0");
        }
        if (newAvailable < 0) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "可借副本数不能为负数");
        }
        if (newAvailable > newTotal) {
            return CommonResponse.error(ErrorCode.BAD_REQUEST.getCode(), "可借副本数不能大于总副本数");
        }
        // 借出中数量保护：总副本数不能小于借出中数量，否则归还时库存无法回补（行锁保证该统计与并发借阅互斥）
        Long activeBorrows = borrowRecordMapper.selectCount(Wrappers.<BorrowRecord>lambdaQuery()
                .eq(BorrowRecord::getBookId, request.getId())
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode()));
        if (activeBorrows != null && newTotal < activeBorrows) {
            return CommonResponse.error(ErrorCode.CONFLICT.getCode(),
                    "总副本数不能小于当前借出中数量（" + activeBorrows + "），请先归还后再调整");
        }
        if (StringUtils.isNotBlank(request.getIsbn())) {
            Long isbnCount = bookMapper.selectCount(Wrappers.<Book>lambdaQuery()
                    .eq(Book::getIsbn, request.getIsbn())
                    .ne(Book::getId, request.getId()));
            if (isbnCount != null && isbnCount > 0) {
                return CommonResponse.error(ErrorCode.CONFLICT.getCode(), "该 ISBN 已存在，请勿重复录入");
            }
        }

        // request 中 null 字段复制后由 MP NOT_NULL 策略跳过更新（部分更新语义），行锁保证并发修改不丢失
        BeanUtils.copyProperties(request, entity, "id");
        entity.setUpdateBy(userId);

        try {
            boolean result = this.updateById(entity);
            return result ? CommonResponse.success("修改成功") : CommonResponse.error("修改失败");
        } catch (DuplicateKeyException e) {
            // 唯一索引兜底的并发 ISBN 撞号：预检查之后其他图书已占用该 ISBN
            return CommonResponse.error(ErrorCode.CONFLICT.getCode(), "该 ISBN 已存在，请勿重复录入");
        }
    }

    /**
     * 删除图书（图书管理接口，参考 QisTradeFlowServiceImpl.deleteTradeFlow 写法）。
     *
     * <p><b>并发控制（SELECT ... FOR UPDATE 行级锁）</b>：
     * 先锁 book 行再做"借阅中"检查与删除——并发借阅的 deductStock（UPDATE book 行）会被阻塞排队，
     * 关闭"检查通过 → 删除前瞬间有人借书"的竞态窗口，不会出现"借阅记录引用已删除图书"的悬空状态；
     * 删除后并发的借阅因库存扣减 0 行自然失败。删除成功后驱逐对应详情缓存。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(cacheNames = "book:detail", key = "#id")
    public CommonResponse deleteBook(Long id) {
        // 锁行读：与并发借阅（deductStock）互斥，保证"借阅中检查 → 删除"窗口内无新借阅插入
        Book entity = bookMapper.selectByIdForUpdate(id);
        if (entity == null) {
            return CommonResponse.error(ErrorCode.NOT_FOUND.getCode(), "该图书数据不存在，请检查入参中的id是否正确");
        }
        Long activeBorrows = borrowRecordMapper.selectCount(Wrappers.<BorrowRecord>lambdaQuery()
                .eq(BorrowRecord::getBookId, id)
                .eq(BorrowRecord::getStatus, BorrowStatusEnum.BORROWED.getCode()));
        if (activeBorrows != null && activeBorrows > 0) {
            return CommonResponse.error(ErrorCode.CONFLICT.getCode(), "该图书存在借阅中的记录，无法删除");
        }

        boolean result = this.removeById(id);
        return result ? CommonResponse.success("删除成功") : CommonResponse.error("删除失败");
    }

    /**
     * 批量装载分类名称：去重后一次 selectBatchIds，返回 分类编号 → 分类名称 映射
     * （列表页可能含几十本书，避免逐行查分类造成 N+1）。
     */
    private Map<Long, String> loadCategoryNames(List<Book> books) {
        if (books == null || books.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Long> categoryIds = books.stream()
                .map(Book::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (categoryIds.isEmpty()) {
            return Collections.emptyMap();
        }
        // 一次 IN 查询装载全部分类名称，避免逐行查分类（N+1）
        return bookCategoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(BookCategory::getId, BookCategory::getName, (a, b) -> a));
    }

    /**
     * 实体转出参 VO（列表路径：分类名称由批量装载结果提供）
     */
    private BookVO toVO(Book book, String categoryName) {
        BookVO vo = new BookVO();
        BeanUtils.copyProperties(book, vo);
        vo.setCategoryName(categoryName);
        return vo;
    }

    /**
     * 补充分类名称到 VO（详情路径：单条查询）
     */
    private void fillCategoryName(BookVO vo) {
        if (vo.getCategoryId() == null) {
            return;
        }
        // 详情路径：单条查询分类名称
        BookCategory category = bookCategoryMapper.selectById(vo.getCategoryId());
        vo.setCategoryName(category != null ? category.getName() : null);
    }

}
