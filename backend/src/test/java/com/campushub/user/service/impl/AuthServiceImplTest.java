package com.campushub.user.service.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.config.JwtProperties;
import com.campushub.config.SessionProperties;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.service.NotificationService;
import com.campushub.point.service.PointService;
import com.campushub.security.UserPrincipal;
import com.campushub.user.entity.User;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.session.SessionTokens;
import com.campushub.user.store.RefreshSessionStore;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AuthServiceImpl} 单元测试：mock 掉 mapper / 密码编码器 / JWT 工具，
 * 只验证服务层的业务分支与状态组装，不连数据库。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AccessTokenService accessTokens;
    @Mock private PointService pointService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private RefreshSessionStore sessions;
    @Mock private com.campushub.user.store.LoginAttemptStore attempts;
    @Spy private JwtProperties jwtProperties = new JwtProperties();
    @Spy private SessionProperties sessionProperties = new SessionProperties();
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void register_persistsHashedUser_withDefaults() {
        when(userMapper.countByUsername(any())).thenReturn(0L);
        when(passwordEncoder.encode("Passw0rd")).thenReturn("HASHED");

        authService.register("alice", "Passw0rd");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("alice");
        assertThat(saved.getPasswordHash()).isEqualTo("HASHED");
        // 注册生成独立的公开昵称
        assertThat(saved.getNickname()).matches("同学[0-9]{6}");
        assertThat(saved.getAuthStatus()).isEqualTo(AuthStatus.UNVERIFIED);
        assertThat(saved.getRole()).isEqualTo(UserRole.USER);
        // 绝不存明文
        assertThat(saved.getPasswordHash()).isNotEqualTo("Passw0rd");
        // 注册成功发欢迎通知（SYSTEM，无业务关联）。
        verify(notificationService).createNotice(any(), eq(NotificationType.SYSTEM),
                any(), any(), isNull(), isNull());
    }

    @Test
    void register_rejectsDuplicateUsername_withConflict() {
        when(userMapper.countByUsername(any())).thenReturn(1L);

        assertThatThrownBy(() -> authService.register("alice", "Passw0rd"))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.USERNAME_ALREADY_EXISTS);
        // 预检命中即拒绝，不应再尝试插入
        verify(userMapper, never()).insert(any(User.class));
        // 注册失败不发欢迎通知
        verify(notificationService, never()).createNotice(any(), any(), any(), any(), any(), any());
    }

    @Test
    void login_returnsToken_whenCredentialsValid() {
        User user = new User();
        user.setId(7L);
        user.setUsername("alice");
        user.setPasswordHash("HASHED");
        user.setRole(UserRole.USER);
        user.setAuthStatus(AuthStatus.APPROVED);
        when(authenticationManager.authenticate(any())).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated(
                        new UserPrincipal(user), null, List.of()));
        when(accessTokens.generateToken(org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(UserRole.USER), org.mockito.ArgumentMatchers.eq(AuthStatus.APPROVED), org.mockito.ArgumentMatchers.anyString())).thenReturn("JWT");

        SessionTokens session = authService.login("alice", "Passw0rd", null);

        assertThat(session.access().getToken()).isEqualTo("JWT");
    }

    @Test
    void login_failsWithUnauthenticated_whenPasswordWrong() {
        User user = new User();
        user.setPasswordHash("HASHED");
        when(authenticationManager.authenticate(any())).thenThrow(
                new BadCredentialsException("Invalid credentials"));

        assertThatThrownBy(() -> authService.login("alice", "wrongpass", null))
                .isInstanceOf(BadCredentialsException.class);
        verify(accessTokens, never()).generateToken(any(), any(), any(), any());
    }

    @Test
    void login_failsWithUnauthenticated_whenUserNotFound() {
        when(authenticationManager.authenticate(any())).thenThrow(
                new BadCredentialsException("Invalid credentials"));

        assertThatThrownBy(() -> authService.login("ghost", "Passw0rd", null))
                .isInstanceOf(BadCredentialsException.class);
        // 服务将凭据校验交给 AuthenticationManager，认证失败时不签发令牌。
        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(accessTokens, never()).generateToken(any(), any(), any(), any());
    }

    @Test
    void authenticationInfrastructureFailureDoesNotCountAsWrongPassword() {
        when(authenticationManager.authenticate(any())).thenThrow(
                new org.springframework.security.authentication.AuthenticationServiceException("unavailable"));
        assertThatThrownBy(() -> authService.login("alice", "Passw0rd", null))
                .isInstanceOf(org.springframework.security.authentication.AuthenticationServiceException.class);
        verify(attempts, never()).recordFailure(anyString());
        verify(attempts, never()).clearFailures(anyString());
        verify(sessions, never()).replace(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @Test
    void cooldownRejectsBeforePasswordVerificationOrSessionReplacement() {
        org.mockito.Mockito.doThrow(new com.campushub.common.error.LoginRateLimitException(60))
                .when(attempts).checkAccount(anyString());
        assertThatThrownBy(() -> authService.login("alice", "Passw0rd", "previous"))
                .isInstanceOf(com.campushub.common.error.LoginRateLimitException.class);
        verify(authenticationManager, never()).authenticate(any());
        verify(sessions, never()).revoke(any());
        verify(sessions, never()).replace(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }
}
