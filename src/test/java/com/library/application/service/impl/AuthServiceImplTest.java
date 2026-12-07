package com.library.application.service.impl;

import com.library.application.model.request.LoginRequest;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.entity.LibraryUser;
import com.library.application.service.impl.AuthServiceImpl;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.security.service.TokenService;
import com.library.infrastructure.web.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录认证服务单元测试（登录认证）。
 *
 * <p>覆盖关键路径：登录成功签发 token / 用户名或密码错误拒绝（401）。
 *
 * @author AlexWang
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private LibraryUserMapper libraryUserMapper;

    @Mock
    private TokenService tokenService;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    @DisplayName("登录成功：凭据校验通过后签发 token")
    void loginSuccess() {
        // given：登录名 + 密码匹配到用户
        when(libraryUserMapper.selectOne(any()))
                .thenReturn(new LibraryUser().setId(1001L).setName("张小明").setLoginName("zhangxm"));
        when(tokenService.createToken(any())).thenReturn("encoded-token");

        // when
        String token = authService.login(new LoginRequest().setLoginName("zhangxm").setPassword("123456"));

        // then
        assertNotNull(token);
        assertEquals("encoded-token", token);
        verify(tokenService).createToken(any());
    }

    @Test
    @DisplayName("用户名或密码错误：拒绝登录（401），不签发 token")
    void loginFailed() {
        // given：凭据不匹配
        when(libraryUserMapper.selectOne(any())).thenReturn(null);

        // when
        CustomException ex = assertThrows(CustomException.class,
                () -> authService.login(new LoginRequest().setLoginName("zhangxm").setPassword("wrong")));

        // then
        assertEquals(ErrorCode.UNAUTHORIZED.getCode(), ex.getCode());
        verify(tokenService, never()).createToken(any());
    }
}
