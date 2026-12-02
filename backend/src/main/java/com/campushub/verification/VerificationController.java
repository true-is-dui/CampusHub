package com.campushub.verification;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.CurrentUserContext;
import com.campushub.security.CurrentUser;
import com.campushub.verification.dto.VerificationSubmitRequest;
import com.campushub.verification.dto.VerificationSubmitResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.campushub.file.ValidImage;

@Tag(name = "实名认证")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class VerificationController {

    private final VerificationReviewService verificationReviewService;

    /** 提交实名认证申请。 */
    @PostMapping(value = "/me/verification", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "提交实名认证")
    public ApiResponse<VerificationSubmitResponse> submitVerification(@CurrentUser CurrentUserContext me,
                                                                      @Valid @ModelAttribute VerificationSubmitRequest request,
                                                                      @ValidImage @RequestPart MultipartFile verificationImage, HttpServletRequest httpRequest) {
        return ApiResponse.ok(verificationReviewService.submitVerification(
                me.getCurrentUserId(), request.getStudentId(), request.getRealName(), verificationImage), RequestIdFilter.requestId(httpRequest));
    }
}
