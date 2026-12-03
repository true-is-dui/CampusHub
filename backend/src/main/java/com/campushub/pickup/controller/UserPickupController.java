package com.campushub.pickup.controller;

import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.pickup.dto.PickupSummary;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.service.PickupService;
import com.campushub.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "代取")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserPickupController {

    private final PickupService pickupService;

    /**
     * 查询当前用户参与的代取服务（role=PUBLISHER / ACCEPTOR）。
     */
    @GetMapping("/me/pickup-requests")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人代取记录")
    public ApiResponse<PageResult<PickupSummary>> myPickups(
            @AuthenticationPrincipal CurrentUserContext me,
            @RequestParam PickupParticipantRole role,
            @RequestParam(required = false) PickupStatus status,
            @Valid PageQuery pageQuery,
            HttpServletRequest httpRequest) {
        Long userId = me.getCurrentUserId();
        PageResult<PickupSummary> result = role == PickupParticipantRole.PUBLISHER
                ? pickupService.queryMyPublished(userId, status, pageQuery)
                : pickupService.queryMyAccepted(userId, status, pageQuery);
        return ApiResponse.ok(result, RequestIdFilter.requestId(httpRequest));
    }
}
