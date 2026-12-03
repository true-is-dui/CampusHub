package com.campushub.evaluation.dto;

import com.campushub.pickup.enums.PickupParticipantRole;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

/**
 * 用户作为发布方或接单方收到的评价统计。
 *
 * <p>从 evaluations 实时聚合计算。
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
