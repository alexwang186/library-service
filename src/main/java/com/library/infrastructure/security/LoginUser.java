package com.library.infrastructure.security;

import lombok.Data;

import java.io.Serializable;

/**
 * 登录用户信息（嵌入 token 的最小用户视图）。
 *
 * <p>说明：参考工程将业务用户实体（SysUser）直接嵌入 MyUserDetails 序列化进 token；
 * 本工程用轻量 LoginUser 代替业务实体——token 只携带认证所需的最小信息
 * （userId/userName），避免业务实体字段变更牵动 token 契约。
 *
 * @author AlexWang
 */
@Data
public class LoginUser implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户编号
     */
    private Long userId;

    /**
     * 用户姓名
     */
    private String userName;
}
