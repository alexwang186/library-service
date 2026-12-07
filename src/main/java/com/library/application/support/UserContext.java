package com.library.application.support;

/**
 * 当前请求用户上下文（ThreadLocal 持有）。
 *
 * <p>生命周期：由 {@code UserContextInterceptor} 在请求进入时写入、
 * 请求完成时清理（防止线程池复用导致的脏数据串号）。
 *
 * @author AlexWang
 */
public class UserContext {

    private static final ThreadLocal<Long> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /**
     * 写入当前请求用户编号
     */
    public static void set(Long userId) {
        HOLDER.set(userId);
    }

    /**
     * 获取当前请求用户编号（拦截器保证非空）
     */
    public static Long getUserId() {
        return HOLDER.get();
    }

    /**
     * 清理（请求结束时调用）
     */
    public static void clear() {
        HOLDER.remove();
    }
}
