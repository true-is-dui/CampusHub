package com.campushub.evaluation.dto;

import com.campushub.evaluation.enums.RatingLevel;
import com.campushub.evaluation.validation.ValidEvaluationContent;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 提交代取服务评价的请求体。
 *
 * <p>被评价人<b>不由前端提交</b>：后端根据 {@code pickupId} 和当前登录用户自动推导
 * （我是发布方则评接单方，反之亦然）。本 DTO 只收评分等级与内容。
 *
 * <p>差评内容必填规则由 {@link ValidEvaluationContent} 校验，错误关联到 {@code content}。
 */
@Data
@ValidEvaluationContent
public class EvaluationCreateRequest {

    /** 评分等级；非法值由绑定阶段拒绝。 */
    @NotNull(message = "评分等级不能为空")
    private RatingLevel ratingLevel;

    /** 评价内容；GOOD/NEUTRAL 可空，BAD 必填。 */
    @Size(max = 300, message = "评价内容不能超过 300 字")
    @Schema(description = "BAD 时必填非空内容，GOOD 和 NEUTRAL 时可省略")
    private String content;
}
