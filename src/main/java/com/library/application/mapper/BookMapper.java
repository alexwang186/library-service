package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.Book;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 图书数据访问层。
 *
 * <p>说明：原子库存操作的 SQL 已迁移到 resources/mybatis/mappers/BookMapper.xml
 * （方法声明保留，SQL 在 XML 中维护，见 DESIGN.md D4）。
 *
 * @author AlexWang
 */
@Mapper
public interface BookMapper extends BaseMapper<Book> {

    /**
     * 原子扣减库存（核心并发控制点，见 DESIGN.md D5；SQL 见 BookMapper.xml）。
     *
     * <p>单条 UPDATE 中同时完成"校验上架、校验库存、扣减"三步：
     * 数据库行锁天然串行化同一本书的并发扣减，条件不满足时受影响行数为 0，
     * 调用方据此判断"无库存或已下架"，无需任何锁框架。
     */
    int deductStock(@Param("bookId") Long bookId);

    /**
     * 原子回补库存（归还/借阅失败补偿场景；SQL 见 BookMapper.xml）。
     *
     * <p>带 available_copies < total_copies 上限条件：防止重复回补导致库存超发（防御性幂等）。
     */
    int restoreStock(@Param("bookId") Long bookId);

    /**
     * 行级锁读图书（修改/删除图书的并发控制点；SQL 见 BookMapper.xml）。
     *
     * <p>SELECT ... FOR UPDATE 必须在事务内执行，锁定 book 行后：
     * 1. 并发"修改图书"之间串行化——后提交者基于前提交者之后的最新值修改，杜绝丢失更新；
     * 2. 与并发"借阅扣减/归还回补"互斥（deductStock/restoreStock 同为 book 行 UPDATE，
     *    行锁冲突自动排队），保证"检查借出中数量 → 修改库存/删除"窗口内没有新借阅插入。
     */
    Book selectByIdForUpdate(@Param("bookId") Long bookId);
}
