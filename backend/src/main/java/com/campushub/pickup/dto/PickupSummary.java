package com.campushub.pickup.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.pickup.PickupCancelReason;
import com.campushub.pickup.PickupStatus;
import com.campushub.pickup.RewardType;
import com.campushub.pickup.Campus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 代取服务通用展示摘要，对应 {@code api_design.yaml} 的 {@code PickupSummary}，
 * 用于「我的发布」「我的接单」列表。与大厅项 {@link PickupRequestSummary} 的差异：
 * 不含 publisher / acceptDeadline，含 completedAt。
 */
@Getter
@Builder
@Schema(requiredProperties = {"pickupId", "campus", "pickupLocation", "deliveryLocation", "itemDescriptionPreview", "rewardType", "rewardAmount", "status", "cancelReason", "createdAt", "completedAt"})
public class PickupSummary {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long pickupId;
    private final Campus campus;
    private final String pickupLocation;
    private final String deliveryLocation;
    private final String itemDescriptionPreview;
    private final RewardType rewardType;
    @Schema(nullable = true)
    private final Integer rewardAmount;
    private final PickupStatus status;
    /** 仅 status=CANCELLED 时非空。 */
    @Schema(nullable = true)
    private final PickupCancelReason cancelReason;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒", nullable = true)
    private final LocalDateTime completedAt;
}
