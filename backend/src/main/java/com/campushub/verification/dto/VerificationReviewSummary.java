package com.campushub.verification.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.verification.ReviewStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/** 管理员审核列表项，对应 api_design.yaml 的 VerificationReviewSummary。 */
@Getter
@Builder
@Schema(requiredProperties = {"id", "userId", "username", "nickname", "studentId", "realName", "status", "rejectReason", "reviewerId", "createdAt", "reviewedAt"})
public class VerificationReviewSummary {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long id;
    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long userId;
    private final String username;
    private final String nickname;
    private final String studentId;
    private final String realName;
    private final ReviewStatus status;
    @Schema(nullable = true)
    private final String rejectReason;
    @Schema(type = "string", pattern = "^[1-9][0-9]*$", nullable = true)
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long reviewerId;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒", nullable = true)
    private final LocalDateTime reviewedAt;
}
