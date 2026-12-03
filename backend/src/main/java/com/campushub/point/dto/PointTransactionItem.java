package com.campushub.point.dto;

import com.campushub.point.enums.PointTransactionType;
import com.campushub.point.entity.PointTransaction;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 积分流水列表项。
 *
 * <p>不直接暴露实体；{@code type} 用 {@link PointTransactionType} 枚举（契约定义为 enum）。
 * {@code relatedPickupId} 对非代取流水（赠送/签到）为 null。
 */
@Getter
@Builder
@Schema(requiredProperties = {"transactionId", "type", "amount", "balanceAfter", "relatedPickupId", "createdAt"})
public class PointTransactionItem {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long transactionId;
    private final PointTransactionType type;
    /** 本次积分变动量，正数入账、负数出账（发布扣减）。 */
    private final Long amount;
    /** 本次变动后的积分余额（>=0）。 */
    private final Long balanceAfter;
    /** 关联代取服务 ID；非代取相关的赠送/签到流水为空。 */
    @Schema(type = "string", pattern = "^[1-9][0-9]*$", nullable = true)
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long relatedPickupId;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;

    /** 实体 → VO。 */
    public static PointTransactionItem from(PointTransaction tx) {
        return PointTransactionItem.builder()
                .transactionId(tx.getId())
                .type(tx.getType())
                .amount(tx.getAmount())
                .balanceAfter(tx.getBalanceAfter())
                .relatedPickupId(tx.getRelatedPickupId())
                .createdAt(tx.getCreatedAt())
                .build();
    }
}
