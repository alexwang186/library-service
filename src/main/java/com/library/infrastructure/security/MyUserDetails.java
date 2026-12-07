package com.library.infrastructure.security;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.io.Serializable;
import java.util.Set;

/**
 * 登录用户身份（参考工程 MyUserDetails 同名同结构，见 qoms）。
 *
 * <p>用途：登录成功时由 TokenService 构造，经 JSON + Base64 编码后作为 token 返回；
 * 每次请求经 X-User 请求头带回，TokenService 解码还原并校验有效期。
 * permissions 预留给后续权限控制（当前无角色体系，恒为 null）。
 *
 * @author AlexWang
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class MyUserDetails implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户唯一标识（登录时签发）
     */
    private String token;

    /**
     * 登录时间（毫秒时间戳）
     */
    private Long loginTime;

    /**
     * 过期时间（毫秒时间戳，TokenService 校验）
     */
    private Long expireTime;

    /**
     * 登录 IP 地址（预留）
     */
    private String ipaddr;

    /**
     * 权限列表（预留，当前无角色体系恒为 null）
     */
    private Set<String> permissions;

    /**
     * 用户信息
     */
    private LoginUser user;

    public MyUserDetails() {
    }

    public MyUserDetails(LoginUser user) {
        this.user = user;
    }
}
