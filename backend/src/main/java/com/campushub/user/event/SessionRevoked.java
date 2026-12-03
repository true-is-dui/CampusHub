package com.campushub.user.event;

/** Redis 已撤销的登录会话。 */
public record SessionRevoked(String sessionId) {}
