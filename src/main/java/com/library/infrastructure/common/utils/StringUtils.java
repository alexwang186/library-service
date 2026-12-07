package com.library.infrastructure.common.utils;

import java.util.Collection;

/**
 * 字符串/对象判空工具类（轻量实现）。
 * 仅沉淀本项目高频使用的判空方法，避免到处写 null 判断；复杂字符串操作请使用 hutool 的 StrUtil。
 *
 * @author AlexWang
 */
public class StringUtils {

    private StringUtils() {
    }

    /**
     * 字符串是否为空（null 或去除首尾空白后长度为 0）
     */
    public static boolean isBlank(String str) {
        return str == null || str.trim().length() == 0;
    }

    /**
     * 字符串是否非空
     */
    public static boolean isNotBlank(String str) {
        return !isBlank(str);
    }

    /**
     * 对象是否为 null
     */
    public static boolean isNull(Object obj) {
        return obj == null;
    }

    /**
     * 对象是否非 null
     */
    public static boolean isNotNull(Object obj) {
        return obj != null;
    }

    /**
     * 集合是否为空（null 或无元素）
     */
    public static boolean isEmpty(Collection<?> coll) {
        return coll == null || coll.isEmpty();
    }

    /**
     * 集合是否非空
     */
    public static boolean isNotEmpty(Collection<?> coll) {
        return !isEmpty(coll);
    }
}
