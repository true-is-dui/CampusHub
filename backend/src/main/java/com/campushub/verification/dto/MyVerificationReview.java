package com.campushub.verification.dto;

import com.campushub.user.StudentIdMasker;
import com.campushub.verification.entity.VerificationReview;
import com.campushub.verification.enums.ReviewStatus;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"reviewId", "realName", "studentIdMasked", "status", "rejectReason", "createdAt", "reviewedAt"})
public record MyVerificationReview(
        @Schema(type = "string", pattern = "^[1-9][0-9]*$")
        @JsonSerialize(using = ToStringSerializer.class) Long reviewId,
        String realName, String studentIdMasked, ReviewStatus status,
        @Schema(nullable = true) String rejectReason,
        @Schema(type = "string", format = "local-date-time") LocalDateTime createdAt,
        @Schema(type = "string", format = "local-date-time", nullable = true) LocalDateTime reviewedAt) {

    public static MyVerificationReview from(VerificationReview review) {
        return new MyVerificationReview(review.getId(), review.getSubmittedRealName(),
                StudentIdMasker.mask(review.getSubmittedStudentId()), review.getStatus(),
                review.getRejectReason(), review.getCreatedAt(), review.getReviewedAt());
    }
}
