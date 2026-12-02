package com.campushub.evaluation.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.pickup.PickupParticipantRole;
import lombok.Builder;
import lombok.Getter;

/**
 * 用户以某一业务角色（发布方 / 接单方）收到的评价统计，对应 {@code api_design.yaml} 的
 * {@code RatingRoleSummary}。
 *
 * <p>动态聚合计算、不缓存（DB 设计 §5.1：好评率统一从 evaluations 实时聚合）。
 * {@code positiveRate} = 好评数 / 评价总数；总数为 0 时由聚合方返回 0.0。
 */
@Getter
@Builder
@Schema(requiredProperties = {"revieweeRoleInBusiness", "positiveCount", "neutralCount", "negativeCount", "totalCount", "positiveRate"})
public class RatingRoleSummary {

    private final PickupParticipantRole revieweeRoleInBusiness;
    private final Integer positiveCount;
    private final Integer neutralCount;
    private final Integer negativeCount;
    private final Integer totalCount;
    @Schema(minimum = "0", maximum = "1", description = "好评数除以评价总数；无评价时为 0")
    private final Double positiveRate;
}
