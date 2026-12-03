package com.campushub.user;

import com.campushub.common.page.PageResult;
import com.campushub.pickup.dto.PickupSummary;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.security.CurrentUserContext;
import com.campushub.user.controller.AuthController;
import com.campushub.user.controller.UserController;
import com.campushub.user.dto.LoginSession;
import com.campushub.user.dto.UserMeResponse;
import com.campushub.user.dto.UserPublicProfile;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import com.campushub.user.service.AuthService;
import com.campushub.user.service.UserService;
import com.campushub.verification.service.VerificationReviewService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户模块 Web 层切片测试：验证路由、参数校验、统一响应包装、鉴权认证链与
 * 全局异常处理是否正确串联。Service 与 JWT 工具以 {@link MockitoBean} 替换，不连数据库。
 *
 * <p>{@code @WebMvcTest} 会装配 Controller，测试显式导入安全配置以装配认证链和身份注入，并加载 {@code GlobalExceptionHandler}，但不加载 Service、
 * Mapper 等非 Web 组件，故对它们用 MockitoBean 显式提供。
 */
@org.springframework.context.annotation.Import({com.campushub.config.SecurityConfig.class, com.campushub.security.SessionCookie.class})
@WebMvcTest(controllers = {AuthController.class, UserController.class, com.campushub.pickup.controller.UserPickupController.class, com.campushub.evaluation.controller.UserEvaluationController.class})
class UserModuleWebTest {
    @MockitoBean private com.campushub.user.store.LoginAttemptStore loginAttempts;


    @Autowired
    private MockMvc mockMvc;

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
    // 认证链依赖 JwtDecoder；Web 切片不加载它，需 MockitoBean 注入
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void register_returnsOk_andDelegatesToService() throws Exception {
        mockMvc.perform(post("/auth/register").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void register_rejectsInvalidPassword_with40001() throws Exception {
        // 密码过短且不含数字，违反 @Size/@Pattern → @Valid 拦截 → 40001
        mockMvc.perform(post("/auth/register").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors").exists());
    }

    @Test
    void login_returnsToken() throws Exception {
        when(authService.login(anyString(), anyString(), org.mockito.ArgumentMatchers.isNull())).thenReturn(com.campushub.security.TestJwt.session("JWT"));

        mockMvc.perform(post("/auth/login").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alice\",\"password\":\"Passw0rd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.token").value("JWT"));
    }

    @Test
    void me_returnsProfile_whenTokenValid() throws Exception {
        // 认证链用 JwtDecoder.decode 还原身份；mock 成返回固定上下文
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        when(userService.getCurrentUser(7L)).thenReturn(UserMeResponse.builder()
                .userId(7L)
                .username("alice")
                .nickname("小爱")
                .studentIdMasked("20******34")
                .authStatus(AuthStatus.APPROVED)
                .role(UserRole.USER)
                .build());

        mockMvc.perform(get("/users/me").header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.userId").value("7"))
                .andExpect(jsonPath("$.data.studentIdMasked").value("20******34"))
                .andExpect(jsonPath("$.data.authStatus").value("APPROVED"));
    }

    @Test
    void me_returns401_whenTokenMissing() throws Exception {
        mockMvc.perform(get("/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void myPickups_missingRole_400() throws Exception {
        // role 为必填查询参数，缺失 → 400
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        mockMvc.perform(get("/users/me/pickup-requests").header("Authorization", "Bearer VALID"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void myPickups_returnsList_whenRoleProvided() throws Exception {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
        when(pickupService.queryMyPublished(any(), any(), any())).thenReturn(
                PageResult.of(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<PickupSummary>(1, 20, 0),
                        java.util.List.of()));

        mockMvc.perform(get("/users/me/pickup-requests")
                        .param("role", PickupParticipantRole.PUBLISHER.name())
                        .param("status", PickupStatus.WAITING_ACCEPT.name())
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.list").isArray());
    }

    // ---------------- 用户公开主页 / 评价（公开访问，白名单放行） ----------------

    @Test
    void publicProfile_isPublic_returnsOk_withoutToken() throws Exception {
        when(userService.getPublicProfile(5L)).thenReturn(
                UserPublicProfile.builder().nickname("小明").college("软件学院").build());

        mockMvc.perform(get("/users/5/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.nickname").value("小明"))
                // 默认 includeRating=false，评价摘要为 null
                .andExpect(jsonPath("$.data.ratingSummary").value(org.hamcrest.Matchers.nullValue()));
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void publicProfile_exposesVerificationResultWithoutReviewState(boolean verified, boolean includeRating)
            throws Exception {
        when(userService.getPublicProfile(5L)).thenReturn(
                UserPublicProfile.builder().nickname("alice").verified(verified).build());
        when(evaluationService.queryUserRatingSummary(5L)).thenReturn(
                com.campushub.evaluation.dto.RatingSummary.builder().userId(5L).build());

        mockMvc.perform(get("/users/5/profile").param("includeRating", Boolean.toString(includeRating)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").isBoolean())
                .andExpect(jsonPath("$.data.verified").value(verified))
                .andExpect(jsonPath("$.data.authStatus").doesNotExist())
                .andExpect(jsonPath("$.data.studentId").doesNotExist())
                .andExpect(jsonPath("$.data.realName").doesNotExist());
    }

    @Test
    void ratingSummary_isPublic_returnsOk_withoutToken() throws Exception {
        when(evaluationService.queryUserRatingSummary(5L)).thenReturn(
                com.campushub.evaluation.dto.RatingSummary.builder().userId(5L).build());

        mockMvc.perform(get("/users/5/rating-summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.userId").value("5"));
    }
}
