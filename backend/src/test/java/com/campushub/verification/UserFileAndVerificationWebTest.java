package com.campushub.verification;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.file.dto.StoredFileContent;
import com.campushub.security.CurrentUserContext;
import com.campushub.user.controller.UserController;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.service.UserService;
import com.campushub.verification.controller.AdminVerificationReviewController;
import com.campushub.verification.controller.VerificationController;
import com.campushub.verification.dto.VerificationReviewSummary;
import com.campushub.verification.dto.VerificationSubmitResponse;
import com.campushub.verification.service.VerificationReviewService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.springframework.context.annotation.Import({com.campushub.config.SecurityConfig.class, com.campushub.security.SessionCookie.class})
@WebMvcTest(controllers = {UserController.class, AdminVerificationReviewController.class, VerificationController.class})
class UserFileAndVerificationWebTest {
    @MockitoBean private com.campushub.user.store.LoginAttemptStore loginAttempts;


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;
    @MockitoBean
    private VerificationReviewService verificationReviewService;
    @MockitoBean
    private com.campushub.pickup.service.PickupService pickupService;
    @MockitoBean
    private com.campushub.notification.service.NotificationService notificationService;
    @MockitoBean
    private com.campushub.evaluation.service.EvaluationService evaluationService;
    @MockitoBean
    private com.campushub.point.service.PointService pointService;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void emptyProfileUpdateReturnsAnObjectValidationError() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        mockMvc.perform(multipart("/users/me/profile").header("Authorization", "Bearer VALID")
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.errors[0].message").value("至少提交一个要修改的字段"));
        verifyNoInteractions(userService);
    }

    @Test
    void invalidAvatarIsBoundToItsActualField() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        mockMvc.perform(multipart("/users/me/profile")
                        .file(new MockMultipartFile("avatar", "avatar.gif", "image/gif", new byte[]{1}))
                        .header("Authorization", "Bearer VALID")
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("avatar"));
        verifyNoInteractions(userService);
    }

    @Test
    void invalidVerificationImageIsBoundToItsActualPart() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        mockMvc.perform(multipart("/users/me/verification")
                        .file(new MockMultipartFile("verificationImage", "proof.gif", "image/gif", new byte[]{1}))
                        .param("studentId", "20260001").param("realName", "小明")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'verificationImage')].message").isNotEmpty());
        verifyNoInteractions(verificationReviewService);
    }

    @Test
    void updateProfile_rejectsDisguisedImageBeforeSaving() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        mockMvc.perform(multipart("/users/me/profile")
                        .file(new MockMultipartFile("avatar", "avatar.png", "image/png", "not an image".getBytes()))
                        .header("Authorization", "Bearer VALID")
                        .with(request -> { request.setMethod("PUT"); return request; }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'avatar')].message").isNotEmpty());
        verifyNoInteractions(userService);
    }

    @Test
    void updateProfile_acceptsMultipartPut() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        MockMultipartFile avatar = new MockMultipartFile(
                "avatar", "avatar.png", "image/png", com.campushub.file.TestImages.bytes("png"));
        MockMultipartHttpServletRequestBuilder request = multipart("/users/me/profile");
        request.file(avatar)
                .param("nickname", "alice")
                .header("Authorization", "Bearer VALID")
                .with(servletRequest -> {
                    servletRequest.setMethod("PUT");
                    return servletRequest;
                });

        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\r\n", "\u3000", "\u2003", "\u00a0", "abcdefghijklmnopqrstu"})
    void updateProfile_rejectsInvalidNicknameBeforeSaving(String nickname) throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));

        mockMvc.perform(multipart("/users/me/profile")
                        .param("nickname", nickname)
                        .header("Authorization", "Bearer VALID")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'nickname')].message").isNotEmpty());

        verifyNoInteractions(userService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"小明", "  小明  ", "小 明", "abcdefghijklmnopqrst"})
    void updateProfile_acceptsValidNickname(String nickname) throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));

        mockMvc.perform(multipart("/users/me/profile")
                        .param("nickname", nickname)
                        .header("Authorization", "Bearer VALID")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isOk());

        verify(userService).updateProfile(7L, nickname, null, null, null);
    }

    @Test
    void updateProfile_allowsOmittingNickname() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));

        mockMvc.perform(multipart("/users/me/profile")
                        .param("college", "软件学院")
                        .header("Authorization", "Bearer VALID")
                        .with(request -> {
                            request.setMethod("PUT");
                            return request;
                        }))
                .andExpect(status().isOk());

        verify(userService).updateProfile(7L, null, null, "软件学院", null);
    }

    @Test
    void submitVerification_returnsReviewing() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.UNVERIFIED));
        when(verificationReviewService.submitVerification(eq(7L), eq("20260001"), eq("张三"), any()))
                .thenReturn(new VerificationSubmitResponse(AuthStatus.REVIEWING));
        MockMultipartFile image = new MockMultipartFile(
                "verificationImage", "card.jpg", "image/jpeg", com.campushub.file.TestImages.bytes("jpeg"));

        mockMvc.perform(multipart("/users/me/verification")
                        .file(image)
                        .param("studentId", "20260001")
                        .param("realName", "张三")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authStatus").value("REVIEWING"));
    }

    @Test
    void avatar_isPublicAndReturnsImageContent() throws Exception {
        when(userService.loadAvatar(7L)).thenReturn(new StoredFileContent(
                new ByteArrayResource(new byte[]{1, 2, 3}), "image/png", 3L));

        mockMvc.perform(get("/users/7/avatar"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(new byte[]{1, 2, 3}));
    }

    @Test
    void securityRejectsAnonymousAndNonAdminReviewAccess() throws Exception {
        when(jwtDecoder.decode("USER"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        var requests = List.of(get("/admin/verification-reviews"),
                get("/admin/verification-reviews/1/image"),
                post("/admin/verification-reviews/1/handle").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"APPROVE\"}"));
        for (var request : requests) {
            mockMvc.perform(request).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
            mockMvc.perform(request.header("Authorization", "Bearer USER")).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
        verifyNoInteractions(verificationReviewService);
    }

    @Test
    void adminCanQueryVerificationReviews() throws Exception {
        when(jwtDecoder.decode("ADMIN"))
                .thenReturn(com.campushub.security.TestJwt.identity(99L, UserRole.ADMIN, AuthStatus.APPROVED));
        when(verificationReviewService.queryReviews(any(), any(PageQuery.class)))
                .thenReturn(PageResult.of(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<VerificationReviewSummary>(1, 20, 0), List.of()));

        mockMvc.perform(get("/admin/verification-reviews")
                        .header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.list").isArray());
    }

    @Test
    void adminHandleRejectValidatesBody() throws Exception {
        when(jwtDecoder.decode("ADMIN"))
                .thenReturn(com.campushub.security.TestJwt.identity(99L, UserRole.ADMIN, AuthStatus.APPROVED));

        mockMvc.perform(post("/admin/verification-reviews/1/handle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'result')].message").value(org.hamcrest.Matchers.hasItem("审核结果不能为空")))
                .andExpect(jsonPath("$.errors[?(@.field == 'reason')].message").doesNotExist());

        verifyNoInteractions(verificationReviewService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"result\":\"REJECT\"}", "{\"result\":\"REJECT\",\"reason\":\"   \"}"})
    void adminHandleRejectWithoutReason_locatesReasonField(String body) throws Exception {
        when(jwtDecoder.decode("ADMIN"))
                .thenReturn(com.campushub.security.TestJwt.identity(99L, UserRole.ADMIN, AuthStatus.APPROVED));

        mockMvc.perform(post("/admin/verification-reviews/1/handle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'reason')].message").value(org.hamcrest.Matchers.hasItem("驳回时必须填写驳回原因")))
                .andExpect(jsonPath("$.errors[?(@.field == 'reasonValidForReject')].message").doesNotExist());

        verifyNoInteractions(verificationReviewService);
    }

    @Test
    void adminCanLoadReviewImage() throws Exception {
        when(jwtDecoder.decode("ADMIN"))
                .thenReturn(com.campushub.security.TestJwt.identity(99L, UserRole.ADMIN, AuthStatus.APPROVED));
        when(verificationReviewService.loadReviewImage(1L)).thenReturn(new StoredFileContent(
                new ByteArrayResource(new byte[]{4, 5, 6}), "image/jpeg", 3L));

        mockMvc.perform(get("/admin/verification-reviews/1/image")
                        .header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(new byte[]{4, 5, 6}));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"result\":\"APPROVE\"}", "{\"result\":\"REJECT\",\"reason\":\"材料不清晰\"}"})
    void adminHandle_acceptsValidReason(String body) throws Exception {
        when(jwtDecoder.decode("ADMIN"))
                .thenReturn(com.campushub.security.TestJwt.identity(99L, UserRole.ADMIN, AuthStatus.APPROVED));

        mockMvc.perform(post("/admin/verification-reviews/1/handle")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }
}
