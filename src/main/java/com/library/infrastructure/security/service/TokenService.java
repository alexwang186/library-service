package com.library.infrastructure.security.service;

import cn.hutool.core.codec.Base64Decoder;
import cn.hutool.core.codec.Base64Encoder;
import cn.hutool.json.JSONUtil;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.common.utils.StringUtils;
import com.library.infrastructure.security.LoginUser;
import com.library.infrastructure.security.MyUserDetails;
import com.library.infrastructure.web.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;

/**
 * token 签发与验证处理（参考工程 TokenService 同名同职责，见 qoms）。
 *
 * <p>token 形态（与参考工程一致）：MyUserDetails 序列化为 JSON 后 Base64 编码，
 * 客户端每次请求放入 X-User 请求头（头部名称配置项 user.header）带回。
 * 服务端无状态校验：解码 + 有效期检查，不依赖服务端会话存储。
 *
 * @author AlexWang
 */
@Component
public class TokenService {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    /**
     * 用户信息请求头名称（配置项 user.header，与参考工程一致）
     */
    @Value("${user.header:X-User}")
    private String userHeader;

    /**
     * token 有效期（分钟，配置项 token.expire-minutes，默认 720 分钟 = 12 小时）
     */
    @Value("${token.expire-minutes:720}")
    private long expireMinutes;

    /**
     * 签发 token：登录成功后调用，返回编码后的 token 字符串
     *
     * @param loginUser 登录用户信息（须含 userId）
     * @return token（JSON + Base64 编码）
     */
    public String createToken(LoginUser loginUser) {
        long now = System.currentTimeMillis();
        MyUserDetails userDetails = new MyUserDetails(loginUser);
        userDetails.setLoginTime(now);
        userDetails.setExpireTime(now + expireMinutes * 60 * 1000);
        String json = JSONUtil.toJsonStr(userDetails);
        String token = Base64Encoder.encode(json);
        userDetails.setToken(token);
        return token;
    }

    /**
     * 获取登录用户身份信息：从请求头解析并校验 token。
     *
     * <p>返回约定（与参考工程一致但更严格）：
     * - 无 X-User 请求头 → 返回 null（调用方/拦截器转译为 401"请先登录"）；
     * - token 非法（解码失败/结构缺失）→ 抛 401"登录凭证无效，请重新登录"；
     * - token 过期 → 抛 401"登录已过期，请重新登录"。
     */
    public MyUserDetails getLoginUser(HttpServletRequest request) {
        String token = request.getHeader(userHeader);
        if (StringUtils.isBlank(token)) {
            return null;
        }
        return parseAndValidate(token);
    }

    /**
     * 解析并校验 token（Base64 解码 → JSON 反序列化 → 有效期检查）
     */
    private MyUserDetails parseAndValidate(String token) {
        try {
            String json = Base64Decoder.decodeStr(token);
            MyUserDetails userDetails = JSONUtil.toBean(json, MyUserDetails.class);
            if (userDetails == null || userDetails.getUser() == null
                    || userDetails.getUser().getUserId() == null) {
                log.warn("token 解析失败：用户信息缺失。token={}", token);
                throw new CustomException(ErrorCode.UNAUTHORIZED, "登录凭证无效，请重新登录");
            }
            if (userDetails.getExpireTime() == null
                    || userDetails.getExpireTime() < System.currentTimeMillis()) {
                log.warn("token 已过期。userId={}", userDetails.getUser().getUserId());
                throw new CustomException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
            }
            return userDetails;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.warn("token 解析失败。token={}", token, e);
            throw new CustomException(ErrorCode.UNAUTHORIZED, "登录凭证无效，请重新登录");
        }
    }
}
