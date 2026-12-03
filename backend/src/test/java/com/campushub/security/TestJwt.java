package com.campushub.security;

import com.campushub.user.dto.LoginSession;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.session.SessionTokens;
import java.time.Instant;
import org.springframework.security.oauth2.jwt.Jwt;

public final class TestJwt {
    public static Jwt identity(Long id, UserRole role, AuthStatus status) {
        return Jwt.withTokenValue("test").header("alg", "HS256").subject(id.toString())
                .claim("role", role.name()).claim("authStatus", status.name())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(900)).build();
    }

    public static SessionTokens session(String token) {
        return new SessionTokens(new LoginSession(token, 900), "test-refresh", Instant.now().plusSeconds(604800));
    }
}
