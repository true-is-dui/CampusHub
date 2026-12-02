package com.campushub.user.impl;

import com.campushub.common.error.BusinessException;
import com.campushub.common.error.ErrorCode;
import com.campushub.common.error.ErrorReason;
import com.campushub.user.User;
import com.campushub.user.AuthStatus;
import com.campushub.file.FileBusinessType;
import com.campushub.file.FileUsage;
import com.campushub.user.UserRole;
import com.campushub.user.UserMapper;
import com.campushub.file.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceImplTest {

    private final UserMapper userMapper = mock(UserMapper.class);
    private final FileStorageService fileStorageService = mock(FileStorageService.class);
    private final UserServiceImpl service = new UserServiceImpl(userMapper, fileStorageService);

    @ParameterizedTest
    @EnumSource(AuthStatus.class)
    void publicProfile_reportsOnlyApprovedUsersAsVerified(AuthStatus status) {
        when(userMapper.selectById(7L)).thenReturn(user(7L, status));

        assertThat(service.getPublicProfile(7L).isVerified()).isEqualTo(status == AuthStatus.APPROVED);
        assertThat(service.getCurrentUser(7L).getAuthStatus()).isEqualTo(status);
    }

    @Test
    void updateProfile_partiallyUpdatesFieldsAndAvatar() {
        User user = user(7L, AuthStatus.UNVERIFIED);
        user.setCollege("old");
        user.setContact("old-contact");
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        MockMultipartFile file = new MockMultipartFile("avatar", "a.png", "image/png", new byte[]{1});
        when(fileStorageService.uploadImage(eq(file), eq(7L), eq(FileUsage.AVATAR),
                eq(FileBusinessType.USER_AVATAR), eq(7L))).thenReturn(99L);

        service.updateProfile(7L, "新昵称", file, "", "wx123");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateProfile(captor.capture());
        User updated = captor.getValue();
        assertThat(updated.getNickname()).isEqualTo("新昵称");
        assertThat(updated.getAvatarFileId()).isEqualTo(99L);
        assertThat(updated.getCollege()).isNull();
        assertThat(updated.getContact()).isEqualTo("wx123");
    }

    @Test
    void markVerificationSubmitted_setsReviewing() {
        User user = user(7L, AuthStatus.REJECTED);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        when(userMapper.submitVerification(any())).thenReturn(1);
        service.markVerificationSubmitted(7L);

        verify(userMapper).submitVerification(7L);
        assertThat(user.getAuthStatus()).isEqualTo(AuthStatus.REVIEWING);
    }

    @Test
    void markVerificationSubmitted_rejectsWhenAlreadyApproved() {
        User user = user(7L, AuthStatus.APPROVED);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        assertThatThrownBy(() -> service.markVerificationSubmitted(7L))
                .isInstanceOf(BusinessException.class);
        verify(userMapper, org.mockito.Mockito.never()).submitVerification(any());
    }

    @Test
    void markVerificationApproved_syncsIdentityAndStatus() {
        User user = user(7L, AuthStatus.REVIEWING);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        when(userMapper.countByStudentId(any(), any())).thenReturn(0L);

        service.markVerificationApproved(7L, "20260001", "张三");

        verify(userMapper).updateIdentity(eq(7L), any(User.class));
        assertThat(user.getAuthStatus()).isEqualTo(AuthStatus.APPROVED);
        assertThat(user.getStudentId()).isEqualTo("20260001");
        assertThat(user.getRealName()).isEqualTo("张三");
    }

    @Test
    void markVerificationApproved_rejectsWhenStudentIdCertifiedByOther() {
        User user = user(7L, AuthStatus.REVIEWING);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        when(userMapper.countByStudentId(any(), any())).thenReturn(1L);

        assertThatThrownBy(() -> service.markVerificationApproved(7L, "20260001", "张三"))
                .isInstanceOf(BusinessException.class);
        verify(userMapper, org.mockito.Mockito.never()).updateIdentity(any(), any());
    }

    @Test
    void markVerificationRejected_setsRejected() {
        User user = user(7L, AuthStatus.REVIEWING);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        service.markVerificationRejected(7L);

        verify(userMapper).updateIdentity(eq(7L), any(User.class));
        assertThat(user.getAuthStatus()).isEqualTo(AuthStatus.REJECTED);
    }

    // ---------------- 积分原语：getPointBalance / applyPointChange ----------------

    @Test
    void getPointBalance_returnsValue() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(120L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        assertThat(service.getPointBalance(7L)).isEqualTo(120L);
    }

    @Test
    void getPointBalance_nullAsZero() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(null);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        assertThat(service.getPointBalance(7L)).isEqualTo(0L);
    }

    @Test
    void applyPointChange_add_returnsBalanceAfter_conditionalUpdate() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(40L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        when(userMapper.updatePointBalance(any(), anyLong(), anyLong(), any())).thenReturn(1);

        long after = service.applyPointChange(7L, 10L, null);

        assertThat(after).isEqualTo(50L);
        assertThat(user.getPointBalance()).isEqualTo(50L);
        verify(userMapper).updatePointBalance(7L, 40L, 50L, null);
    }

    @Test
    void applyPointChange_deduct_insufficient_throwsInsufficientPoints_noUpdate() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(5L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);

        assertThatThrownBy(() -> service.applyPointChange(7L, -10L, null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        // 余额不足在落库前拦截，不写库。
        verify(userMapper, never()).updatePointBalance(any(), anyLong(), anyLong(), any());
    }

    @Test
    void applyPointChange_concurrentBalance_throwsConflict() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(40L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        // 余额条件更新影响行数 0 → 并发冲突。
        when(userMapper.updatePointBalance(any(), anyLong(), anyLong(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.applyPointChange(7L, 10L, null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void applyPointChange_checkIn_conflict_throwsAlreadyChecked() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(10L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        // 带签到日期条件的更新影响行数 0 → 当日已签到。
        when(userMapper.updatePointBalance(any(), anyLong(), anyLong(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.applyPointChange(7L, 5L, LocalDate.now()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrors())
                .isEqualTo(java.util.Map.of("reason", ErrorReason.ALREADY_CHECKED_IN_TODAY.name()));
    }

    @Test
    void applyPointChange_checkIn_success_setsDateAndBalance() {
        User user = user(7L, AuthStatus.APPROVED);
        user.setPointBalance(10L);
        when(userMapper.selectById(any(Long.class))).thenReturn(user);
        when(userMapper.updatePointBalance(any(), anyLong(), anyLong(), any())).thenReturn(1);

        LocalDate today = LocalDate.now();
        long after = service.applyPointChange(7L, 5L, today);

        assertThat(after).isEqualTo(15L);
        assertThat(user.getLastCheckInDate()).isEqualTo(today);
    }

    private User user(Long id, AuthStatus authStatus) {
        User user = new User();
        user.setId(id);
        user.setUsername("alice");
        user.setNickname("alice");
        user.setAuthStatus(authStatus);
        user.setRole(UserRole.USER);
        return user;
    }
}
