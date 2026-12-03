package com.campushub.user.service.impl;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.file.enums.FileBusinessType;
import com.campushub.file.enums.FileUsage;
import com.campushub.file.service.FileStorageService;
import com.campushub.user.entity.User;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.mapper.UserMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
    void updateProfile_passesOnlySubmittedFieldsAndSchedulesReplacedAvatar() {
        User user = user(7L, AuthStatus.UNVERIFIED);
        user.setAvatarFileId(20L);
        when(userMapper.selectForUpdate(7L)).thenReturn(user);
        MockMultipartFile file = new MockMultipartFile("avatar", "a.png", "image/png", new byte[]{1});
        when(fileStorageService.uploadImage(eq(file), eq(7L), eq(FileUsage.AVATAR),
                eq(FileBusinessType.USER_AVATAR), eq(7L))).thenReturn(99L);
        when(userMapper.updateProfile(7L, "新昵称", 99L, "", null)).thenReturn(1);

        service.updateProfile(7L, " 新昵称 ", file, " ", null);

        verify(userMapper).updateProfile(7L, "新昵称", 99L, "", null);
        verify(fileStorageService).deleteAfterCommit(20L);
    }

    @Test
    void updateProfile_withoutAvatarKeepsTheExistingFile() {
        User user = user(7L, AuthStatus.UNVERIFIED);
        user.setAvatarFileId(20L);
        when(userMapper.selectForUpdate(7L)).thenReturn(user);
        when(userMapper.updateProfile(7L, "新昵称", null, null, null)).thenReturn(1);

        service.updateProfile(7L, "新昵称", null, null, null);

        verify(fileStorageService, never()).deleteAfterCommit(any());
    }

    @Test
    void updateProfile_failedReferenceUpdateDoesNotScheduleCleanup() {
        User user = user(7L, AuthStatus.UNVERIFIED);
        user.setAvatarFileId(20L);
        when(userMapper.selectForUpdate(7L)).thenReturn(user);
        when(fileStorageService.uploadImage(any(), any(), any(), any(), any())).thenReturn(99L);

        assertThatThrownBy(() -> service.updateProfile(7L, null,
                new MockMultipartFile("avatar", new byte[]{1}), null, null))
                .isInstanceOf(IllegalStateException.class);
        verify(fileStorageService, never()).deleteAfterCommit(any());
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
    void applyPointChange_returnsCurrentBalanceAfterAtomicUpdate() {
        User updated = user(7L, AuthStatus.APPROVED);
        updated.setPointBalance(50L);
        when(userMapper.updatePointBalance(7L, 10L, null)).thenReturn(1);
        when(userMapper.selectForUpdate(7L)).thenReturn(updated);

        assertThat(service.applyPointChange(7L, 10L, null)).isEqualTo(50L);
        verify(userMapper, never()).selectById(any(Long.class));
    }

    @Test
    void applyPointChange_insufficientBalanceReportsInsufficientPoints() {
        when(userMapper.selectForUpdate(7L)).thenReturn(user(7L, AuthStatus.APPROVED));
        assertThatThrownBy(() -> service.applyPointChange(7L, -10L, null))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_POINTS);
    }

    @Test
    void applyPointChange_repeatedCheckInReportsAlreadyCheckedIn() {
        when(userMapper.selectForUpdate(7L)).thenReturn(user(7L, AuthStatus.APPROVED));
        assertThatThrownBy(() -> service.applyPointChange(7L, 5L, LocalDate.now()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ALREADY_CHECKED_IN_TODAY);
    }

    @Test
    void applyPointChange_missingUserReportsNotFound() {
        assertThatThrownBy(() -> service.applyPointChange(7L, 5L, LocalDate.now()))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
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
