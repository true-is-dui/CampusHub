package com.campushub.verification.controller;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.file.validation.ValidImage;
import com.campushub.security.CurrentUserContext;
import com.campushub.verification.dto.MyVerificationReview;
import com.campushub.verification.dto.VerificationSubmitRequest;
import com.campushub.verification.dto.VerificationSubmitResponse;
import com.campushub.verification.service.VerificationReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "实名认证")
@RestController
@RequestMapping("/users/me/verification")
@RequiredArgsConstructor
public class VerificationController {

    private final VerificationReviewService verificationReviewService;

    /** 提交实名认证申请。 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "提交实名认证")
    public ApiResponse<VerificationSubmitResponse> submitVerification(
            @AuthenticationPrincipal CurrentUserContext me,
            @Valid @ModelAttribute VerificationSubmitRequest request,
            @ValidImage @RequestPart MultipartFile verificationImage,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                verificationReviewService.submitVerification( me.getCurrentUserId(), request.getStudentId(), request.getRealName(), verificationImage),
                RequestIdFilter.requestId(httpRequest));
    }

    @GetMapping("/{reviewId}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人指定实名申请")
    public ApiResponse<MyVerificationReview> myVerificationReview(
            @AuthenticationPrincipal CurrentUserContext me,
            @PathVariable @Positive
            @Parameter(schema = @Schema(type = "string", pattern = "^[1-9][0-9]*$")) Long reviewId,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(verificationReviewService.myVerificationReview(me.getCurrentUserId(), reviewId),
                RequestIdFilter.requestId(httpRequest));
    }
}
