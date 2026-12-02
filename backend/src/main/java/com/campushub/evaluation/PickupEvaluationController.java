package com.campushub.evaluation;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.CurrentUserContext;
import com.campushub.evaluation.dto.EvaluationCreateRequest;
import com.campushub.evaluation.dto.EvaluationEligibility;
import com.campushub.evaluation.dto.EvaluationSubmitResult;
import com.campushub.evaluation.dto.PickupEvaluationItem;
import com.campushub.evaluation.dto.ReceivedEvaluationDetail;
import com.campushub.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "评价")
@RestController
@RequestMapping("/pickup-requests")
@RequiredArgsConstructor
public class PickupEvaluationController {

    private final EvaluationService evaluationService;

    /**
     * 提交代取服务评价。被评价人不由前端提交，后端按 pickupId + 当前用户推导。
     */
    @PostMapping("/{pickupId}/evaluations")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "评价另一参与者")
    public ApiResponse<EvaluationSubmitResult> submitEvaluation(
            @CurrentUser CurrentUserContext me,
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId,
            @Valid @RequestBody EvaluationCreateRequest request, HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.submitEvaluation(pickupId, me.getCurrentUserId(), request), RequestIdFilter.requestId(httpRequest));
    }

    /** 查询该代取服务下已提交的双方评价列表（仅服务参与者可见：含评价者身份与完整内容）。 */
    @GetMapping("/{pickupId}/evaluations")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询双方完整评价")
    public ApiResponse<List<PickupEvaluationItem>> pickupEvaluations(
            @CurrentUser CurrentUserContext me,
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.queryPickupEvaluations(pickupId, me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }

    /** 查询当前用户对该代取服务的评价资格（供前端决定是否展示评价入口）。 */
    @GetMapping("/{pickupId}/evaluation-eligibility")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询评价资格")
    public ApiResponse<EvaluationEligibility> evaluationEligibility(
            @CurrentUser CurrentUserContext me,
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.queryEvaluationEligibility(pickupId, me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }

    /** 查询当前用户在该代取服务中收到的评价（供评价通知跳转展示）。 */
    @GetMapping("/{pickupId}/received-evaluation")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人收到的评价")
    public ApiResponse<ReceivedEvaluationDetail> receivedEvaluation(
            @CurrentUser CurrentUserContext me,
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.queryReceivedEvaluation(pickupId, me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }
}
