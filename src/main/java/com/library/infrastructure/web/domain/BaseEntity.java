package com.library.infrastructure.web.domain;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * Entity 基类：所有持久化实体继承它，统一获得审计字段与扩展参数。
 *
 * <p>createTime/updateTime 标注了 MyBatis-Plus 的自动填充，
 * 由各服务的 {@code AutoFillConfig}（MetaObjectHandler）在插入/更新时统一赋值，
 * 业务代码无需手工维护时间戳。
 *
 * @author AlexWang
 */
@Data
public class BaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 创建者
     */
    private String createBy;

    /**
     * 创建时间（插入时自动填充）
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    /**
     * 更新者
     */
    private String updateBy;

    /**
     * 更新时间（插入/更新时自动填充）
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;

    /**
     * 备注
     */
    private String remark;

}
