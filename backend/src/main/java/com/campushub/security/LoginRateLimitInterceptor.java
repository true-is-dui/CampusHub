package com.campushub.security;

import com.campushub.user.store.LoginAttemptStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.HandlerInterceptor;

@RequiredArgsConstructor
public class LoginRateLimitInterceptor implements HandlerInterceptor {
    private final LoginAttemptStore attempts;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("POST".equals(request.getMethod())) attempts.checkIp(request.getRemoteAddr());
        return true;
    }
}
