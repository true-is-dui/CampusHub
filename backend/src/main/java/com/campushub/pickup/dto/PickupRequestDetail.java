package com.campushub.pickup.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.user.dto.UserSummary;

import com.campushub.pickup.PickupCancelReason;
import com.campushub.pickup.PickupStatus;
import com.campushub.pickup.RewardType;
import com.campushub.pickup.Campus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 代取服务详情，对应 {@code api_design.yaml} 的 {@code PickupRequestDetail}
 * （= PickupRequestSummary + 完整物品说明 + 接单方/接单时间/完成时间）。
 *
 * <p>契约以 allOf 继承 Summary，这里展平为独立字段以便 {@code @Builder} 组装；
 * 字段名与契约一一对应。取件凭证、完成凭证图片不在详情中返回（走受保护图片接口）。
 */
@Getter
@Builder
@Schema(requiredProperties = {"pickupId", "campus", "pickupLocation", "deliveryLocation", "itemDescriptionPreview", "rewardType", "rewardAmount", "status", "cancelReason", "publisher", "acceptDeadline", "createdAt", "itemDescription", "acceptor", "acceptedAt", "completedAt"})
public class PickupRequestDetail {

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
    @Schema(nullable = true)
    private final PickupCancelReason cancelReason;
    private final UserSummary publisher;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime acceptDeadline;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;

    /** 完整物品说明。 */
    private final String itemDescription;
    /** 接单方公开摘要；未接单时为空。 */
    @Schema(nullable = true)
    private final UserSummary acceptor;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒", nullable = true)
    private final LocalDateTime acceptedAt;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒", nullable = true)
    private final LocalDateTime completedAt;
}
