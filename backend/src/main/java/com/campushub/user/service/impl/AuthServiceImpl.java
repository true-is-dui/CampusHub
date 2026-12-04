package com.campushub.user.service.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.config.JwtProperties;
import com.campushub.config.SessionProperties;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.point.service.PointService;
import com.campushub.security.CurrentUserContext;
import com.campushub.security.UserPrincipal;
import com.campushub.user.dto.LoginSession;
import com.campushub.user.entity.User;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.service.AuthService;
import com.campushub.user.session.RefreshCredential;
import com.campushub.user.session.SessionTokens;
import com.campushub.user.store.LoginAttemptStore;
import com.campushub.user.store.RefreshSessionStore;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号注册与令牌会话管理。
 *
 * <p>注册：先查用户名是否占用（{@code selectCount} 只问存在性，不取整行），命中即抛
 * 409；并发下两个请求同时通过预检时，由 users 表唯一约束 {@code uk_users_username}
 * 兜底，捕获 {@link DuplicateKeyException} 同样翻成 409。密码以 BCrypt 加盐哈希存储。
 *
 * <p>AuthenticationManager 校验登录凭据；认证成功后创建刷新会话并签发访问令牌。
 * 刷新会话轮换时读取当前用户身份，退出时撤销对应会话。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final AuthenticationManager authenticationManager;
    private final RefreshSessionStore sessions;
    private final LoginAttemptStore attempts;
    private final JwtProperties jwtProperties;
    private final SessionProperties sessionProperties;
    private final NotificationService notificationService;
    private final PointService pointService;

    @Override
    @Transactional
    public void register(String username, String rawPassword) {
        // 预检：用户名是否已被占用
        Long existing = userMapper.countByUsername(username);
        if (existing != null && existing > 0) {
            throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS);
        }

        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setNickname("同学" + ThreadLocalRandom.current().nextInt(100000, 1000000));
        user.setAuthStatus(AuthStatus.UNVERIFIED);
        user.setRole(UserRole.USER);

        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            // 并发兜底：预检与插入之间另一个请求抢先插入了同名用户
            throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS);
        }

        pointService.openAccount(user.getId());
        // 注册成功欢迎通知（引导完成实名认证）；insert 后主键已回填。
        notificationService.createNotice(user.getId(), NotificationType.SYSTEM,
                "欢迎加入校园代取", "注册成功！完成实名认证即可发布和接单代取服务。", null, null);
    }

    @Override
    public SessionTokens login(String username, String rawPassword, String previousRefreshToken) {
        // 以数据库识别出的账号归并限流，保持与用户名唯一索引的比较规则一致。
        User account = userMapper.selectByUsername(username);
        String subject = account == null ? "username:" + username.toLowerCase(Locale.ROOT) : "user:" + account.getId();
        attempts.checkAccount(subject);
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, rawPassword));
        } catch (BadCredentialsException exception) {
            attempts.recordFailure(subject);
            throw exception;
        }
        attempts.clearFailures(subject);
        var user = (UserPrincipal) authentication.getPrincipal();
        var credential = RefreshCredential.create();
        Instant expiresAt = Instant.now().plus(sessionProperties.getLifetime());
        var result = tokens(user, credential, expiresAt);
        sessions.replace(RefreshCredential.parse(previousRefreshToken), credential, user.getCurrentUserId(), expiresAt);
        return result;
    }

    @Override
    public SessionTokens refresh(String refreshToken) {
        var previous = RefreshCredential.parse(refreshToken);
        if (previous == null) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        var session = sessions.validate(previous);
        User user = userMapper.selectById(session.userId());
        if (user == null) {
            sessions.revoke(previous);
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
        var next = RefreshCredential.next(previous.sessionId());
        var result = tokens(new CurrentUserContext(user.getId(), user.getRole(), user.getAuthStatus()),
                next, session.expiresAt());
        sessions.rotate(previous, next);
        return result;
    }

    @Override
    public void logout(String refreshToken) {
        var credential = RefreshCredential.parse(refreshToken);
        if (credential != null) sessions.revoke(credential);
    }

    @Override
    public Instant requireActiveSession(String sessionId, long userId) {
        return sessions.requireActive(sessionId, userId).expiresAt();
    }

    private SessionTokens tokens(CurrentUserContext user, RefreshCredential credential, Instant expiresAt) {
        var access = new LoginSession(accessTokens.generateToken(user.getCurrentUserId(), user.getRole(), user.getAuthStatus(), credential.sessionId()),
                jwtProperties.getExpiration().toSeconds());
        return new SessionTokens(access, credential.value(), expiresAt);
    }

}
