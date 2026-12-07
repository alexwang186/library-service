package com.library.application.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.library.application.model.request.LoginRequest;
import com.library.application.service.IAuthService;
import com.library.application.mapper.LibraryUserMapper;
import com.library.application.model.entity.LibraryUser;
import com.library.infrastructure.common.exception.CustomException;
import com.library.infrastructure.security.LoginUser;
import com.library.infrastructure.security.service.TokenService;
import com.library.infrastructure.web.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 认证领域服务实现。
 *
 * <p>登录流程：按登录名 + 密码查询用户 → 校验通过后由 TokenService 签发 token。
 * 校验失败统一返回 401"用户名或密码错误"（不区分"用户不存在"与"密码错误"，
 * 避免被用于探测有效账号——常见安全实践）。
 *
 * <p>密码存储说明（假设 H10）：演示环境明文存储，生产环境必须改为加盐哈希
 * （BCrypt 等），登录校验与入库逻辑点集中在本服务，替换成本低。
 *
 * @author AlexWang
 */
@Service
public class AuthServiceImpl implements IAuthService {

    @Autowired
    private LibraryUserMapper libraryUserMapper;

    @Autowired
    private TokenService tokenService;

    /**
     * 用户登录：校验凭据并签发 token
     */
    @Override
    public String login(LoginRequest request) {
        LibraryUser user = libraryUserMapper.selectOne(Wrappers.<LibraryUser>lambdaQuery()
                .eq(LibraryUser::getLoginName, request.getLoginName())
                .eq(LibraryUser::getPassword, request.getPassword()));
        if (user == null) {
            throw new CustomException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(user.getId());
        loginUser.setUserName(user.getName());
        return tokenService.createToken(loginUser);
    }


}
