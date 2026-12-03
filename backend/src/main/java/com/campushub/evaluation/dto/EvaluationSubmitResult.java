package com.campushub.evaluation.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

/**
 * 新提交评价的编号。
 */
@Getter
@Builder
@Schema(requiredProperties = {"evaluationId"})
public class EvaluationSubmitResult {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long evaluationId;
}
