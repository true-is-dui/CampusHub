package com.campushub.user.service;

import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;

public interface AccessTokenService {
    String generateToken(Long userId, UserRole role, AuthStatus authStatus, String sessionId);
}
