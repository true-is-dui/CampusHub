package com.campushub.evaluation.controller;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.evaluation.dto.EvaluationHistorySummary;
import com.campushub.evaluation.dto.RatingSummary;
import com.campushub.evaluation.dto.ReceivedEvaluationDetail;
import com.campushub.evaluation.service.EvaluationService;
import com.campushub.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "评价")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserEvaluationController {

    private final EvaluationService evaluationService;

    /**
     * 查询用户好评率摘要（公开访问）。
     */
    @GetMapping("/{userId}/rating-summary")
    @Operation(summary = "查询分角色好评率")
    public ApiResponse<RatingSummary> ratingSummary(
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long userId,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.queryUserRatingSummary(userId),
                RequestIdFilter.requestId(httpRequest));
    }

    /** 查询用户收到的评价列表（公开访问，分页）。委托 {@link EvaluationService}。 */
    @GetMapping("/{userId}/evaluations")
    @Operation(summary = "查询公开评价摘要")
    public ApiResponse<PageResult<EvaluationHistorySummary>> userEvaluations(
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long userId,
            @Valid PageQuery pageQuery,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                evaluationService.queryUserEvaluations(userId, pageQuery),
                RequestIdFilter.requestId(httpRequest));
    }

    @GetMapping("/me/received-evaluations/{evaluationId}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人收到的指定评价")
    public ApiResponse<ReceivedEvaluationDetail> receivedEvaluationById(
            @AuthenticationPrincipal CurrentUserContext me,
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long evaluationId,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(evaluationService.receivedEvaluationById(me.getCurrentUserId(), evaluationId),
                RequestIdFilter.requestId(httpRequest));
    }
}
