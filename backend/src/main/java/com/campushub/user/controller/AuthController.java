package com.campushub.user.controller;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.security.SessionCookie;
import com.campushub.user.dto.LoginRequest;
import com.campushub.user.dto.LoginSession;
import com.campushub.user.dto.RegisterRequest;
import com.campushub.user.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "账号")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final SessionCookie cookie;
    private final CookieCsrfTokenRepository csrfTokens;

    @GetMapping("/csrf")
    @Operation(summary = "获取认证操作的 CSRF Cookie")
    public ApiResponse<Void> csrf(@Parameter(hidden = true) CsrfToken token,
            HttpServletRequest request, HttpServletResponse response) {
        token.getToken();
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @PostMapping("/register")
    @Operation(summary = "注册账号")
    public ApiResponse<Void> register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request) {
        authService.register(body.getUsername(), body.getPassword());
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @PostMapping("/login")
    @Operation(summary = "登录并创建会话")
    public ApiResponse<LoginSession> login(@Valid @RequestBody LoginRequest body,
            @CookieValue(name = SessionCookie.NAME, required = false) String refreshToken,
            HttpServletRequest request, HttpServletResponse response) {
        var tokens = authService.login(body.getUsername(), body.getPassword(), refreshToken);
        csrfTokens.saveToken(null, request, response);
        cookie.write(response, tokens);
        return ApiResponse.ok(tokens.access(), RequestIdFilter.requestId(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "轮换刷新凭据并签发访问令牌")
    public ApiResponse<LoginSession> refresh(
            @CookieValue(name = SessionCookie.NAME, required = false) String refreshToken,
            HttpServletRequest request, HttpServletResponse response) {
        var tokens = authService.refresh(refreshToken);
        cookie.write(response, tokens);
        return ApiResponse.ok(tokens.access(), RequestIdFilter.requestId(request));
    }

    @PostMapping("/logout")
    @Operation(summary = "撤销当前登录会话")
    public ApiResponse<Void> logout(
            @CookieValue(name = SessionCookie.NAME, required = false) String refreshToken,
            HttpServletRequest request, HttpServletResponse response) {
        authService.logout(refreshToken);
        cookie.clear(response);
        csrfTokens.saveToken(null, request, response);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
