package com.campushub.security;

import com.campushub.config.SessionProperties;
import com.campushub.user.session.SessionTokens;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SessionCookie {
    public static final String NAME = "campushub-refresh";
    private final SessionProperties properties;

    public void write(HttpServletResponse response, SessionTokens tokens) {
        set(response, tokens.refreshToken(), Duration.between(Instant.now(), tokens.expiresAt()));
    }

    public void clear(HttpServletResponse response) {
        set(response, "", Duration.ZERO);
    }

    private void set(HttpServletResponse response, String token, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(NAME, token).httpOnly(true)
                .secure(properties.isCookieSecure()).sameSite("Strict").path("/api/v1/auth")
                .maxAge(maxAge).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    }
}
