package com.campushub.security;

import com.campushub.common.CurrentUserContext;
import java.util.List;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** 保留框架 JWT 认证元数据，同时向业务接口提供当前用户身份。 */
public class UserJwtAuthenticationToken extends JwtAuthenticationToken {
    private final CurrentUserContext user;

    public UserJwtAuthenticationToken(Jwt token, CurrentUserContext user) {
        super(token, List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        this.user = user;
    }

    @Override
    public CurrentUserContext getPrincipal() {
        return user;
    }
}
