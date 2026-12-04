package com.campushub.point.controller;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.point.dto.CheckInResult;
import com.campushub.point.dto.PointBalanceResponse;
import com.campushub.point.dto.PointTransactionItem;
import com.campushub.point.enums.PointTransactionType;
import com.campushub.point.service.PointService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "积分")
@RestController
@RequestMapping("/users/me")
@RequiredArgsConstructor
public class PointController {

    private final PointService pointService;

    /** 查询当前用户的平台积分余额。委托 {@link PointService}。 */
    @GetMapping("/point-balance")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询积分余额")
    public ApiResponse<PointBalanceResponse> pointBalance(
            @AuthenticationPrincipal CurrentUserContext me,
            HttpServletRequest httpRequest) {
        long balance = pointService.getBalance(me.getCurrentUserId());
        return ApiResponse.ok(new PointBalanceResponse(balance), RequestIdFilter.requestId(httpRequest));
    }

    /** 每日签到领取积分（每日一次，重复签到返回 409）。委托 {@link PointService}。 */
    @PostMapping("/check-in")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "每日签到")
    public ApiResponse<CheckInResult> checkIn(
            @AuthenticationPrincipal CurrentUserContext me,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                pointService.checkIn(me.getCurrentUserId()),
                RequestIdFilter.requestId(httpRequest));
    }

    /**
     * 查询当前用户的积分流水（分页，按创建时间倒序，可按 {@code type} 筛选）。
     * 委托 {@link PointService}。
     */
    @GetMapping("/point-transactions")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询积分流水")
    public ApiResponse<PageResult<PointTransactionItem>> pointTransactions(
            @AuthenticationPrincipal CurrentUserContext me,
            @RequestParam(required = false) PointTransactionType type,
            @Valid PageQuery pageQuery,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                pointService.queryTransactions(me.getCurrentUserId(), type, pageQuery),
                RequestIdFilter.requestId(httpRequest));
    }

    @GetMapping("/point-transactions/{transactionId}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人指定积分流水")
    public ApiResponse<PointTransactionItem> pointTransaction(
            @AuthenticationPrincipal CurrentUserContext me,
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long transactionId,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(pointService.pointTransaction(me.getCurrentUserId(), transactionId),
                RequestIdFilter.requestId(httpRequest));
    }
}
