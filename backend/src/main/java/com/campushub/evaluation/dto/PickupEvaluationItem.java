package com.campushub.evaluation.dto;

import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.evaluation.entity.Evaluation;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.user.dto.UserSummary;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 某个代取服务下的一条评价展示项。
 *
 * <p>用于代取详情页展示双方互评；评价表中只存被评价人在业务中的角色，评价者角色可由双方关系推导。
 */
@Getter
@Builder
@Schema(requiredProperties = {"evaluationId", "reviewer", "reviewerRoleInBusiness", "reviewee", "revieweeRoleInBusiness", "ratingLevel", "content", "createdAt"})
public class PickupEvaluationItem {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long evaluationId;
    private final UserSummary reviewer;
    private final PickupParticipantRole reviewerRoleInBusiness;
    private final UserSummary reviewee;
    private final PickupParticipantRole revieweeRoleInBusiness;
    private final RatingLevel ratingLevel;
    @Schema(nullable = true)
    private final String content;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;

    public static PickupEvaluationItem from(Evaluation evaluation, UserSummary reviewer, UserSummary reviewee,
                                            PickupParticipantRole reviewerRole) {
        return PickupEvaluationItem.builder()
                .evaluationId(evaluation.getId())
                .reviewer(reviewer)
                .reviewerRoleInBusiness(reviewerRole)
                .reviewee(reviewee)
                .revieweeRoleInBusiness(evaluation.getRevieweeRole())
                .ratingLevel(evaluation.getRatingLevel())
                .content(evaluation.getContent())
                .createdAt(evaluation.getCreatedAt())
                .build();
    }
}
