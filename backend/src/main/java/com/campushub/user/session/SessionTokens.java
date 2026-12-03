package com.campushub.user.session;

import com.campushub.user.dto.LoginSession;
import java.time.Instant;

/** 认证服务的内部结果，刷新凭据由协议层写入 Cookie。 */
public record SessionTokens(LoginSession access, String refreshToken, Instant expiresAt) {}
