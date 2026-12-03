package com.campushub.pickup;

import com.campushub.common.page.PageResult;
import com.campushub.evaluation.dto.PickupEvaluationItem;
import com.campushub.evaluation.dto.ReceivedEvaluationDetail;
import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.pickup.controller.PickupController;
import com.campushub.pickup.dto.PickupCancelResult;
import com.campushub.pickup.dto.PickupRequestSummary;
import com.campushub.pickup.enums.PickupCancelReason;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.security.CurrentUserContext;
import com.campushub.user.dto.UserSummary;
import com.campushub.user.enums.AuthStatus;
import com.campushub.user.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 代取模块 Web 层切片测试：验证路由、公开 / 受保护接口的鉴权拦截、参数校验与统一响应包装。
 * PickupService 与 JwtDecoder 以 {@link MockitoBean} 替换，不连数据库。
 */
@org.springframework.context.annotation.Import({com.campushub.config.SecurityConfig.class, com.campushub.security.SessionCookie.class})
@WebMvcTest(controllers = {PickupController.class, com.campushub.evaluation.controller.PickupEvaluationController.class})
class PickupModuleWebTest {
    @MockitoBean private com.campushub.user.store.LoginAttemptStore loginAttempts;


    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PickupService pickupService;
    @MockitoBean
    private com.campushub.evaluation.service.EvaluationService evaluationService;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void stubToken() {
        when(jwtDecoder.decode("VALID"))
                .thenReturn(com.campushub.security.TestJwt.identity(7L, UserRole.USER, AuthStatus.APPROVED));
    }

    @Test
    void hall_isPublic_returnsOk_withoutToken() throws Exception {
        when(pickupService.queryHall(any(), any(), any()))
                .thenReturn(PageResult.of(new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 20),
                        List.<PickupRequestSummary>of()));

        mockMvc.perform(get("/pickup-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.list").isArray());
    }

    @Test
    void detail_isPublic_returnsOk_withoutToken() throws Exception {
        when(pickupService.queryDetail(5L)).thenReturn(null);

        mockMvc.perform(get("/pickup-requests/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    @Test
    void accept_requiresAuth_401WithoutToken() throws Exception {
        mockMvc.perform(post("/pickup-requests/5/accept"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void credential_requiresAuth_401WithoutToken() throws Exception {
        // 受保护图片接口：路径多一段，不在可选鉴权放行范围内
        mockMvc.perform(get("/pickup-requests/5/credential"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void cancel_returnsCancelled_whenAuthenticated() throws Exception {
        when(pickupService.cancelPickup(5L, 7L, "改主意了"))
                .thenReturn(PickupCancelResult.builder()
                        .status(PickupStatus.CANCELLED)
                        .cancelReason(PickupCancelReason.USER_CANCELLED)
                        .build());

        mockMvc.perform(post("/pickup-requests/5/cancel")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"改主意了\"}")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("USER_CANCELLED"));
    }

    @ParameterizedTest
    @CsvSource({
            "PAID,,400,rewardAmount",
            "PAID,20,200,",
            "PAID,1,200,",
            "PAID,200,200,",
            "UNPAID,,200,",
            "UNPAID,20,400,rewardAmount",
            ",,400,rewardType",
            "PAID,0,400,rewardAmount",
            "PAID,201,400,rewardAmount",
            "PAID,2147483648,400,rewardAmount",
            "PAID,20.5,400,rewardAmount"
    })
    void publish_validatesRewardFields(String rewardType, String rewardAmount,
                                      int expectedStatus, String errorField) throws Exception {
        var request = multipart("/pickup-requests")
                        .file(new MockMultipartFile("pickupCredential", "pickup.png", "image/png", com.campushub.file.TestImages.bytes("png")))
                        .param("campus", "XIANLIN")
                        .param("pickupLocation", "快递站")
                        .param("deliveryLocation", "宿舍楼")
                        .param("itemDescription", "包裹")
                        .param("acceptDeadline", LocalDateTime.now().plusHours(1).toString())
                        .header("Authorization", "Bearer VALID");
        if (rewardType != null) request.param("rewardType", rewardType);
        if (rewardAmount != null) request.param("rewardAmount", rewardAmount);

        var result = mockMvc.perform(request).andExpect(status().is(expectedStatus));
        if (errorField != null) {
            result.andExpect(jsonPath("$.errors[?(@.field == '" + errorField + "')].message").isNotEmpty())
                    .andExpect(jsonPath("$.errors[?(@.field == 'rewardAmountConsistent')].message").doesNotExist());
            verifyNoInteractions(pickupService);
        } else {
            result.andExpect(jsonPath("$.code").value("SUCCESS"));
        }
    }

    // ---------------- 评价接口 ----------------

    @Test
    void submitEvaluation_requiresAuth_401WithoutToken() throws Exception {
        // 受保护写接口：路径两段，不在可选鉴权放行范围内
        mockMvc.perform(post("/pickup-requests/5/evaluations")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"ratingLevel\":\"GOOD\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"ratingLevel\":\"BAD\"}", "{\"ratingLevel\":\"BAD\",\"content\":\"   \"}"})
    void submitEvaluation_badWithoutContent_locatesContentField(String body) throws Exception {
        mockMvc.perform(post("/pickup-requests/5/evaluations")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[?(@.field == 'content')].message").value(org.hamcrest.Matchers.hasItem("差评必须填写评价内容")))
                .andExpect(jsonPath("$.errors[?(@.field == 'contentConsistentForBad')].message").doesNotExist());

        verifyNoInteractions(evaluationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"ratingLevel\":\"GOOD\"}",
            "{\"ratingLevel\":\"NEUTRAL\"}",
            "{\"ratingLevel\":\"BAD\",\"content\":\"包裹送错了\"}"
    })
    void submitEvaluation_acceptsValidContent(String body) throws Exception {
        mockMvc.perform(post("/pickup-requests/5/evaluations")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"));
    }

    @Test
    void submitEvaluation_missingRating_locatesRatingLevelField() throws Exception {
        mockMvc.perform(post("/pickup-requests/5/evaluations")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{}")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[?(@.field == 'ratingLevel')].message").value(org.hamcrest.Matchers.hasItem("评分等级不能为空")))
                .andExpect(jsonPath("$.errors[?(@.field == 'content')].message").doesNotExist());

        verifyNoInteractions(evaluationService);
    }

    @Test
    void evaluationEligibility_requiresAuth_401WithoutToken() throws Exception {
        mockMvc.perform(get("/pickup-requests/5/evaluation-eligibility"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void pickupEvaluations_requiresAuth_401WithoutToken() throws Exception {
        mockMvc.perform(get("/pickup-requests/5/evaluations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void pickupEvaluations_returnsList_whenAuthenticated() throws Exception {
        when(evaluationService.queryPickupEvaluations(5L, 7L))
                .thenReturn(List.of(PickupEvaluationItem.builder()
                        .evaluationId(12L)
                        .reviewer(UserSummary.builder().userId(7L).nickname("发布侠").build())
                        .reviewerRoleInBusiness(PickupParticipantRole.PUBLISHER)
                        .reviewee(UserSummary.builder().userId(8L).nickname("接单侠").build())
                        .revieweeRoleInBusiness(PickupParticipantRole.ACCEPTOR)
                        .ratingLevel(RatingLevel.GOOD)
                        .content("很快")
                        .build()));

        mockMvc.perform(get("/pickup-requests/5/evaluations")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].evaluationId").value("12"))
                .andExpect(jsonPath("$.data[0].reviewer.nickname").value("发布侠"))
                .andExpect(jsonPath("$.data[0].reviewee.nickname").value("接单侠"))
                .andExpect(jsonPath("$.data[0].ratingLevel").value("GOOD"));
    }

    @Test
    void receivedEvaluation_returnsCurrentUsersReceivedEvaluation() throws Exception {
        when(evaluationService.queryReceivedEvaluation(5L, 7L))
                .thenReturn(ReceivedEvaluationDetail.builder()
                        .evaluationId(12L)
                        .reviewer(UserSummary.builder().userId(8L).nickname("接单侠").build())
                        .revieweeRoleInBusiness(PickupParticipantRole.PUBLISHER)
                        .ratingLevel(RatingLevel.GOOD)
                        .content("沟通很清楚")
                        .build());

        mockMvc.perform(get("/pickup-requests/5/received-evaluation")
                        .header("Authorization", "Bearer VALID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.evaluationId").value("12"))
                .andExpect(jsonPath("$.data.reviewer.userId").value("8"))
                .andExpect(jsonPath("$.data.ratingLevel").value("GOOD"))
                .andExpect(jsonPath("$.data.content").value("沟通很清楚"));
    }
}
