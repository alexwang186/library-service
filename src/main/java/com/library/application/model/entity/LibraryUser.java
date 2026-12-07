package com.library.application.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.library.infrastructure.web.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * <p>
 * 图书馆用户表（演示用）
 * </p>
 *
 * <p>范围说明（起登录认证纳入本题范围，假设 H2 更新）：
 * 本表同时承载认证凭据（login_name/password，唯一索引）与业务所需的用户基础信息
 * （借阅时校验用户存在、冗余姓名）；登录成功后签发 token，见 AuthController/TokenService。
 *
 * @author AlexWang
 * @since 2026-12-07
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@TableName("library_user")
public class LibraryUser extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 用户编号（与 X-User 请求头（token）对应）
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 姓名
     */
    private String name;

    /**
     * 邮箱
     */
    private String email;

    /**
     * 登录名（唯一；登录认证新增）
     */
    private String loginName;

    /**
     * 登录密码（登录认证新增；演示环境明文存储，生产必须加密，见 DESIGN.md H10）
     */
    private String password;

    /**
     * 身份证号（新增；自助柜台/管理员场景凭身份证识别借阅人，见 DESIGN.md D17）
     */
    private String idNo;

    /**
     * 角色：1-读者 2-管理员（新增；管理员可登录后为读者办理借还，见 DESIGN.md H12）
     */
    private Integer role;
}
