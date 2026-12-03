package com.campushub.pickup.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.pickup.enums.PickupCancelReason;
import com.campushub.pickup.enums.PickupStatus;
import lombok.Builder;
import lombok.Getter;

/**
 * 代取取消结果，包含取消后的状态和原因。
 *
 * <p>status 固定流转为 CANCELLED；cancelReason=USER_CANCELLED（发布方主动取消）。
 * 有报酬服务取消时将发布时扣减的积分退回发布方账户，积分变动经 PointService。
 */
@Getter
@Builder
@Schema(requiredProperties = {"status", "cancelReason"})
public class PickupCancelResult {

    private final PickupStatus status;
    private final PickupCancelReason cancelReason;
}
