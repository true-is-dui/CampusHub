package com.campushub.security;

import com.campushub.common.CurrentUserContext;
import com.campushub.user.AuthStatus;
import com.campushub.user.UserRole;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;

/** 将已验证的 JWT 身份映射为业务入口参数。 */
public class CurrentUserIdentity {
    public CurrentUserContext fromJwt(Jwt jwt) {
        if (jwt == null) return null;
        try {
            long id = Long.parseLong(jwt.getSubject());
            if (id <= 0) throw new IllegalArgumentException("Invalid subject");
            return new CurrentUserContext(id, UserRole.valueOf(jwt.getClaimAsString("role")),
                    AuthStatus.valueOf(jwt.getClaimAsString("authStatus")));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new BadCredentialsException("Invalid token identity", exception);
        }
    }
}
