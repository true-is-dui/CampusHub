package com.campushub.pickup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.pickup.PickupStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 完成确认响应，对应 {@code api_design.yaml}
 * {@code /pickup-requests/{id}/completion-confirmation} 的 data（{@code status} + {@code completedAt}）。
 *
 * <p>status 固定流转为 COMPLETED；有报酬服务在确认完成时把发布时扣减的报酬积分转入接单方账户，
 * 积分变动经 PointService（无报酬服务不涉及积分）。
 */
@Getter
@Builder
@Schema(requiredProperties = {"status", "completedAt"})
public class CompletionConfirmResult {

    private final PickupStatus status;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime completedAt;
}
