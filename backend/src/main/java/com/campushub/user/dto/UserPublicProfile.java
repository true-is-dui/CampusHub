package com.campushub.user.dto;

import com.campushub.evaluation.dto.RatingSummary;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

/**
 * 用户公开主页，对应 {@code api_design.yaml} 的 {@code UserPublicProfile}
 * （{@code GET /users/{userId}/profile}，公开访问）。
 *
 * <p>只暴露公开资料（昵称/学院/联系方式）+ 可选评价摘要，绝不含学号、真实姓名、认证材料等
 * 隐私字段（FR-UM-03）。{@code ratingSummary} 仅当查询参数 {@code includeRating=true} 时填充，
 * 否则为 null（契约要求）。
 */
@Getter
@Builder
@Schema(requiredProperties = {"nickname", "verified", "college", "contact", "ratingSummary"})
public class UserPublicProfile {

    private final String nickname;
    @Schema(description = "是否已通过实名认证", requiredMode = Schema.RequiredMode.REQUIRED)
    private final boolean verified;
    /** 学院，选填；未填写为 null。 */
    @Schema(nullable = true)
    private final String college;
    /** 公开联系方式，选填；未填写为 null。 */
    @Schema(nullable = true)
    private final String contact;
    /** 评价统计摘要；仅 includeRating=true 时返回，否则为 null。 */
    @Schema(nullable = true)
    private final RatingSummary ratingSummary;
}
