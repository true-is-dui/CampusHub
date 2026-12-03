package com.campushub.user;

/** Redis 已撤销的登录会话。 */
public record SessionRevoked(String sessionId) {}
