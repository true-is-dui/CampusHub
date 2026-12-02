package com.campushub.verification;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.CurrentUserContext;
import com.campushub.common.PageQuery;
import com.campushub.common.PageResult;
import com.campushub.file.StoredFileContent;
import com.campushub.security.CurrentUser;
import com.campushub.verification.dto.AdminHandleRequest;
import com.campushub.verification.dto.VerificationReviewSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 管理员实名认证审核接口。 */
@Validated
@Tag(name = "实名审核")
@RestController
@RequestMapping("/admin/verification-reviews")
@RequiredArgsConstructor
public class AdminVerificationReviewController {

    private final VerificationReviewService verificationReviewService;

    @GetMapping
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询实名认证申请")
    public ApiResponse<PageResult<VerificationReviewSummary>> queryReviews(
            @CurrentUser CurrentUserContext admin,
            @RequestParam(required = false) ReviewStatus status,
            @Valid PageQuery pageQuery, HttpServletRequest httpRequest) {
        return ApiResponse.ok(verificationReviewService.queryReviews(admin, status, pageQuery), RequestIdFilter.requestId(httpRequest));
    }

    @PostMapping("/{reviewId}/handle")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "审核实名认证")
    public ApiResponse<Void> handleReview(@CurrentUser CurrentUserContext admin,
                                          @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long reviewId,
                                          @Valid @RequestBody AdminHandleRequest request, HttpServletRequest httpRequest) {
        verificationReviewService.handleReview(admin, reviewId, request);
        return ApiResponse.ok(RequestIdFilter.requestId(httpRequest));
    }

    @GetMapping("/{reviewId}/image")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "读取认证材料")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "图片内容",
        content = {
            @Content(mediaType = "image/jpeg",
                schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png",
                schema = @Schema(type = "string", format = "binary"))
        })
    public ResponseEntity<Resource> getReviewImage(@CurrentUser CurrentUserContext admin,
                                                   @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long reviewId) {
        StoredFileContent content = verificationReviewService.loadReviewImage(admin, reviewId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.getMimeType()))
                .contentLength(content.getFileSize())
                .body(content.getResource());
    }
}
