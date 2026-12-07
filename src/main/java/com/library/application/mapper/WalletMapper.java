package com.library.application.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.library.application.model.entity.Wallet;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;

/**
 * 钱包数据访问层。
 *
 * <p>说明：余额原子操作的 SQL 已迁移到 resources/mybatis/mappers/WalletMapper.xml
 * （方法声明保留，SQL 在 XML 中维护，见 DESIGN.md D4）。
 *
 * <p>余额变动全部走原子 UPDATE（与图书库存扣减同一并发控制模式，见 DESIGN.md D5）：
 * 扣钱带 {@code balance >= 金额} 条件——并发下由行锁串行化，余额永不为负，
 * 条件不满足时受影响行数为 0，调用方据此判断"余额不足"，无需任何锁框架。
 *
 * @author AlexWang
 */
@Mapper
public interface WalletMapper extends BaseMapper<Wallet> {

    /**
     * 原子加钱（充值/押金退还等入账场景，无条件；SQL 见 WalletMapper.xml）
     */
    int addBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /**
     * 原子扣钱（办卡费/押金/违约金场景；SQL 见 WalletMapper.xml）。
     *
     * <p>WHERE balance >= amount：并发扣款由行锁串行化，永不透支；
     * 返回 0 行 = 余额不足，调用方转译为业务异常。
     */
    int deductBalance(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /**
     * 余额清零（退卡退款场景；SQL 见 WalletMapper.xml）。
     *
     * <p>带 balance > 0 条件：防止重复退款导致出现负余额（防御性幂等）。
     */
    int zeroBalance(@Param("userId") Long userId);
}
