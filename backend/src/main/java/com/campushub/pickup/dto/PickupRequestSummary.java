package com.campushub.pickup.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.user.dto.UserSummary;

import com.campushub.pickup.enums.PickupCancelReason;
import com.campushub.pickup.enums.PickupStatus;
import com.campushub.pickup.enums.RewardType;
import com.campushub.pickup.enums.Campus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 代取大厅列表项。
 */
@Getter
@Builder
@Schema(requiredProperties = {"pickupId", "campus", "pickupLocation", "deliveryLocation", "itemDescriptionPreview", "rewardType", "rewardAmount", "status", "cancelReason", "publisher", "acceptDeadline", "createdAt"})
public class PickupRequestSummary {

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
    private final UserSummary publisher;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime acceptDeadline;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;
}
