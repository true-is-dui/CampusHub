package com.campushub.integration;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.BusinessException;
import com.campushub.pickup.dto.CompletionConfirmResult;
import com.campushub.pickup.dto.PickupAcceptResult;
import com.campushub.pickup.dto.PickupCreateResult;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.user.dto.LoginSession;
import com.campushub.user.dto.UserMeResponse;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.service.AuthService;
import com.campushub.user.service.UserService;
import com.campushub.verification.service.VerificationReviewService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 面向 P4 核心链路的 HTTP 集成测试：
 * 使用完整 Spring Boot Web 上下文、真实 JWT 解析链路和 MockMvc，
 * 通过替换 service bean 避免数据库依赖，重点验证路由、鉴权、参数校验、
 * 统一响应和跨控制器主流程。
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration"
})
@AutoConfigureMockMvc
class CoreFlowIntegrationTest {
    @MockitoBean private com.campushub.file.task.FileCleanup fileCleanup;
    @MockitoBean private com.campushub.notification.stream.NotificationStreams streams;
    @MockitoBean private com.campushub.user.store.LoginAttemptStore loginAttempts;
    @MockitoBean private org.springframework.security.core.userdetails.UserDetailsService identityLoader;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokens;

    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private UserService userService;
    @MockitoBean
    private VerificationReviewService verificationReviewService;
    @MockitoBean
    private PickupService pickupService;
    @MockitoBean
    private com.campushub.notification.service.NotificationService notificationService;
    @MockitoBean
    private com.campushub.evaluation.service.EvaluationService evaluationService;
    @MockitoBean
    private com.campushub.point.service.PointService pointService;

    @Test
    void normalFlow_registerLoginPublishAcceptUploadProofAndComplete() throws Exception {
        String publisherToken = accessTokens.generateToken(7L, UserRole.USER, AuthStatus.APPROVED, "session");
        String acceptorToken = accessTokens.generateToken(8L, UserRole.USER, AuthStatus.APPROVED, "session");

        when(authService.login("publisher", "Passw0rd", null)).thenReturn(com.campushub.security.TestJwt.session(publisherToken));
        when(authService.login("runner", "Passw0rd", null)).thenReturn(com.campushub.security.TestJwt.session(acceptorToken));
        when(userService.getCurrentUser(7L)).thenReturn(UserMeResponse.builder()
                .userId(7L)
                .username("publisher")
                .nickname("发布方")
                .authStatus(AuthStatus.APPROVED)
                .role(UserRole.USER)
                .build());
        when(pickupService.publishPickup(eq(7L), any(), any())).thenReturn(PickupCreateResult.builder()
                .pickupId(101L)
                .status(PickupStatus.WAITING_ACCEPT)
                .build());
        when(pickupService.acceptPickup(101L, 8L)).thenReturn(PickupAcceptResult.builder()
                .status(PickupStatus.IN_PROGRESS)
                .acceptedAt(LocalDateTime.now())
                .build());
        when(pickupService.confirmComplete(101L, 7L)).thenReturn(CompletionConfirmResult.builder()
                .status(PickupStatus.COMPLETED)
                .completedAt(LocalDateTime.now())
                .build());

        mockMvc.perform(post("/auth/register").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"publisher\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        mockMvc.perform(post("/auth/login").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"publisher\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value(publisherToken));

        mockMvc.perform(get("/users/me").header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("publisher"));

        mockMvc.perform(multipart("/pickup-requests")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "pickupCredential", "pickup.png", "image/png", com.campushub.file.TestImages.bytes("png")))
                        .param("campus", "XIANLIN")
                        .param("pickupLocation", "菜鸟驿站")
                        .param("deliveryLocation", "教学楼A")
                        .param("itemDescription", "书籍")
                        .param("rewardType", "UNPAID")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(2).toString())
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pickupId").value("101"))
                .andExpect(jsonPath("$.data.status").value("WAITING_ACCEPT"));

        mockMvc.perform(post("/auth/login").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"runner\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").value(acceptorToken));

        mockMvc.perform(post("/pickup-requests/101/accept")
                        .header("Authorization", "Bearer " + acceptorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"));

        mockMvc.perform(multipart("/pickup-requests/101/completion-proof")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "proofImage", "proof.png", "image/png", com.campushub.file.TestImages.bytes("png")))
                        .header("Authorization", "Bearer " + acceptorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));

        mockMvc.perform(post("/pickup-requests/101/completion-confirmation")
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void abnormalFlow_publishWithoutLogin_returns401() throws Exception {
        mockMvc.perform(multipart("/pickup-requests")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "pickupCredential", "pickup.png", "image/png", com.campushub.file.TestImages.bytes("png")))
                        .param("campus", "XIANLIN")
                        .param("pickupLocation", "A")
                        .param("deliveryLocation", "B")
                        .param("itemDescription", "书籍")
                        .param("rewardType", "UNPAID")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(1).toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void abnormalFlow_publishWithInvalidRewardPayload_returns40001() throws Exception {
        String publisherToken = accessTokens.generateToken(7L, UserRole.USER, AuthStatus.APPROVED, "session");

        mockMvc.perform(multipart("/pickup-requests")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "pickupCredential", "pickup.png", "image/png", com.campushub.file.TestImages.bytes("png")))
                        .param("campus", "XIANLIN")
                        .param("pickupLocation", "A")
                        .param("deliveryLocation", "B")
                        .param("itemDescription", "书籍")
                        .param("rewardType", "PAID")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(1).toString())
                        .header("Authorization", "Bearer " + publisherToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'rewardAmount')].message").exists());
    }

    @Test
    void abnormalFlow_duplicateAccept_returns40901() throws Exception {
        String acceptorToken = accessTokens.generateToken(8L, UserRole.USER, AuthStatus.APPROVED, "session");
        doThrow(new BusinessException(ErrorCode.PICKUP_STATE_CONFLICT, "该需求已被其他用户接单"))
                .when(pickupService).acceptPickup(101L, 8L);

        mockMvc.perform(post("/pickup-requests/101/accept")
                        .header("Authorization", "Bearer " + acceptorToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PICKUP_STATE_CONFLICT"))
                .andExpect(jsonPath("$.message").value("该需求已被其他用户接单"));
    }
}
