package com.campushub.evaluation;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.PageQuery;
import com.campushub.common.PageResult;
import com.campushub.evaluation.dto.EvaluationHistorySummary;
import com.campushub.evaluation.dto.RatingSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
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
    public ApiResponse<RatingSummary> ratingSummary(@PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long userId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(evaluationService.queryUserRatingSummary(userId), RequestIdFilter.requestId(httpRequest));
    }

    /** 查询用户收到的评价列表（公开访问，分页）。委托 {@link EvaluationService}。 */
    @GetMapping("/{userId}/evaluations")
    @Operation(summary = "查询公开评价摘要")
    public ApiResponse<PageResult<EvaluationHistorySummary>> userEvaluations(
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long userId,
            @Valid PageQuery pageQuery, HttpServletRequest httpRequest) {
        return ApiResponse.ok(evaluationService.queryUserEvaluations(userId, pageQuery), RequestIdFilter.requestId(httpRequest));
    }
}
