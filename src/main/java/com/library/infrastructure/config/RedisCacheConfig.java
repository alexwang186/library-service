package com.library.infrastructure.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurerSupport;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

/**
 * Redis 缓存配置（单体化后全局唯一）。
 *
 * <p>缓存策略说明（见 DESIGN.md D8）：
 * 1. 仅缓存图书详情（book:detail，读多写少、键空间小），默认 TTL 30 分钟；
 * 2. 列表接口不缓存——分页 × 关键词组合键空间爆炸，且"可借数"对实时性敏感；
 * 3. 库存扣减/回补时通过 @CacheEvict 精确驱逐对应详情缓存；
 * 4. 缓存值用 Jackson 序列化支持复杂对象，key 用字符串序列化便于排查；
 * 5. disableCachingNullValues 防止缓存穿透（null 值不落缓存）。
 *
 * <p><b>手动部署的健壮性设计</b>：
 * 缓存被设计为<b>可用性不依赖 Redis</b>——通过 {@link CacheErrorHandler} 优雅降级：
 * Redis 不可用时（未安装/宕机/网络不通），缓存读写异常仅记录 WARN 日志，
 * 业务直接穿透到数据库正常响应。因此手动部署**只需 MySQL**，Redis 是可选加速项。
 *
 * @author AlexWang
 */
@Configuration
@EnableCaching
public class RedisCacheConfig extends CachingConfigurerSupport {

    private static final Logger log = LoggerFactory.getLogger(RedisCacheConfig.class);

    /**
     * 缓存默认 TTL：30 分钟
     */
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(30);

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(DEFAULT_TTL)
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(new GenericJackson2JsonRedisSerializer()))
                .disableCachingNullValues();
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(config)
                .build();
    }

    /**
     * 缓存异常处理器：Redis 不可用时优雅降级。
     *
     * <p>处理原则：
     * - 读缓存失败 → 视为缓存未命中（get 返回 null），业务直接查库；
     * - 写缓存/驱逐失败 → 吞掉异常仅记日志（缓存是加速项，不是数据源，允许丢失）；
     * 任何缓存故障都不允许影响核心业务（借阅/归还/支付）的可用性。
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
                log.warn("缓存读取失败，已降级为直接查库。cache={}, key={}", cache.getName(), key, exception);
            }

            @Override
            public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
                log.warn("缓存写入失败，已降级为不缓存。cache={}, key={}", cache.getName(), key, exception);
            }

            @Override
            public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
                log.warn("缓存驱逐失败，已降级为不驱逐。cache={}, key={}", cache.getName(), key, exception);
            }

            @Override
            public void handleCacheClearError(RuntimeException exception, Cache cache) {
                log.warn("缓存清空失败，已降级为不清空。cache={}", cache.getName(), exception);
            }
        };
    }
}
