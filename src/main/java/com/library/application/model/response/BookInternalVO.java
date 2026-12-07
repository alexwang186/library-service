package com.library.application.model.response;

import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serializable;

/**
 * 图书内部视图对象（供借阅域进程内调用，早期的 /internal 接口已随单体化移除）。
 *
 * <p>与公开 VO 的差异：包含 contentUrl（借阅成功后的阅读授权）、
 * 且不隐藏下架图书（下架校验由借阅服务结合状态字段完成）。
 * 此对象不缓存——借阅操作强依赖其新鲜度（见 DESIGN.md D8）。
 *
 * @author AlexWang
 */
@Data
@Accessors(chain = true)
public class BookInternalVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 图书编号
     */
    private Long id;

    /**
     * 书名
     */
    private String title;

    /**
     * 状态：1-上架 0-下架
     */
    private Integer status;

    /**

    /**
     * 数字内容地址
     */
    private String contentUrl;
}
