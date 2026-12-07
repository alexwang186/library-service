package com.library.infrastructure.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 审计字段自动填充器（与参考工程 AutoFillConfig 同名同职责，单体化后全局唯一）。
 *
 * <p>配合 BaseEntity 上的 @TableField(fill = ...) 注解：
 * 插入时自动填充 createTime/updateTime，更新时自动填充 updateTime，
 * 业务代码无需手工维护时间戳，保证审计字段的一致性。
 *
 * @author AlexWang
 */
@Component
public class AutoFillConfig implements MetaObjectHandler {

    /**
     * 插入时填充
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        Date now = new Date();
        this.strictInsertFill(metaObject, "createTime", Date.class, now);
        this.strictInsertFill(metaObject, "updateTime", Date.class, now);
    }

    /**
     * 更新时填充
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        this.strictUpdateFill(metaObject, "updateTime", Date.class, new Date());
    }
}
