package com.campushub.evaluation.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

/**
 * 提交评价的返回体，对应 {@code api_design.yaml} 中 {@code POST /pickup-requests/{pickupId}/evaluations}
 * 成功响应的内联 {@code data}（仅含 {@code evaluationId}）。
 */
@Getter
@Builder
@Schema(requiredProperties = {"evaluationId"})
public class EvaluationSubmitResult {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long evaluationId;
}
