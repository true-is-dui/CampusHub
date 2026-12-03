package com.campushub.pickup.dto;

import com.campushub.pickup.enums.PickupStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 接单成功后的状态和接单时间。
 */
@Getter
@Builder
@Schema(requiredProperties = {"status", "acceptedAt"})
public class PickupAcceptResult {

    private final PickupStatus status;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime acceptedAt;
}
