package com.library.infrastructure.security.service;

import cn.hutool.core.codec.Base64Encoder;
import cn.hutool.json.JSONUtil;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.security.LoginUser;
import com.library.infrastructure.security.MyUserDetails;
import com.library.infrastructure.web.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import javax.servlet.http.HttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * Token 签发与验证单元测试（登录认证）。
 *
 * <p>覆盖关键路径：签发-解析往返 / 无 token / token 非法 / token 过期。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class TokenServiceTest {

    @Mock
    private HttpServletRequest request;

    @InjectMocks
    private TokenService tokenService;

    @BeforeEach
    void setUp() {
        // @Value 字段手工注入（默认值与 application.properties 保持一致）
        ReflectionTestUtils.setField(tokenService, "userHeader", "X-User");
        ReflectionTestUtils.setField(tokenService, "expireMinutes", 720L);
    }

    /**
     * 构造登录用户
     */
    private LoginUser mockLoginUser() {
        LoginUser user = new LoginUser();
        user.setUserId(1001L);
        user.setUserName("张小明");
        return user;
    }

    @Test
    @DisplayName("签发-解析往返：token 可解码还原用户身份，有效期正常")
    void createAndParseToken() {
        // given：签发 token 后放入请求头
        String token = tokenService.createToken(mockLoginUser());
        when(request.getHeader("X-User")).thenReturn(token);

        // when
        MyUserDetails loginUser = tokenService.getLoginUser(request);

        // then：用户信息还原，登录时间与过期时间齐备且未过期
        assertNotNull(loginUser);
        assertEquals(1001L, loginUser.getUser().getUserId());
        assertEquals("张小明", loginUser.getUser().getUserName());
        assertNotNull(loginUser.getLoginTime());
        assertNotNull(loginUser.getExpireTime());
        assertEquals(true, loginUser.getExpireTime() > System.currentTimeMillis());
    }

    @Test
    @DisplayName("无 token：返回 null（拦截器转译为 401 请先登录）")
    void noTokenReturnsNull() {
        when(request.getHeader("X-User")).thenReturn(null);

        assertNull(tokenService.getLoginUser(request));
    }

    @Test
    @DisplayName("token 非法：抛 401 登录凭证无效")
    void invalidToken() {
        when(request.getHeader("X-User")).thenReturn("not-a-valid-token");

        CustomException ex = assertThrows(CustomException.class, () -> tokenService.getLoginUser(request));

        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("token 过期：抛 401 登录已过期")
    void expiredToken() {
        // given：手工构造过期 token（expireTime 在 1 小时前）
        MyUserDetails expired = new MyUserDetails(mockLoginUser());
        expired.setLoginTime(System.currentTimeMillis() - 2 * 60 * 60 * 1000);
        expired.setExpireTime(System.currentTimeMillis() - 60 * 60 * 1000);
        String token = Base64Encoder.encode(JSONUtil.toJsonStr(expired));
        when(request.getHeader("X-User")).thenReturn(token);

        // when
        CustomException ex = assertThrows(CustomException.class, () -> tokenService.getLoginUser(request));

        // then
        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
    }
}
