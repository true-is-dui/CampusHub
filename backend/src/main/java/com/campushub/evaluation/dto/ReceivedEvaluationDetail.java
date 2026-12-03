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
 * 当前用户收到的某次代取服务评价详情。
 *
 * <p>用于站内评价通知落地页：只允许被评价人本人按 pickupId 查询，因此可以展示评价者摘要和完整内容。
 */
@Getter
@Builder
@Schema(requiredProperties = {"evaluationId", "reviewer", "revieweeRoleInBusiness", "ratingLevel", "content", "createdAt"})
public class ReceivedEvaluationDetail {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long evaluationId;
    private final UserSummary reviewer;
    private final PickupParticipantRole revieweeRoleInBusiness;
    private final RatingLevel ratingLevel;
    @Schema(nullable = true)
    private final String content;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;

    public static ReceivedEvaluationDetail from(Evaluation evaluation, UserSummary reviewer) {
        return ReceivedEvaluationDetail.builder()
                .evaluationId(evaluation.getId())
                .reviewer(reviewer)
                .revieweeRoleInBusiness(evaluation.getRevieweeRole())
                .ratingLevel(evaluation.getRatingLevel())
                .content(evaluation.getContent())
                .createdAt(evaluation.getCreatedAt())
                .build();
    }
}
