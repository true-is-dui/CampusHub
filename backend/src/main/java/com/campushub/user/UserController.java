package com.campushub.user;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.CurrentUserContext;
import com.campushub.evaluation.EvaluationService;
import com.campushub.evaluation.dto.RatingSummary;
import com.campushub.file.StoredFileContent;
import com.campushub.security.CurrentUser;
import com.campushub.user.dto.UpdateProfileRequest;
import com.campushub.user.dto.UserMeResponse;
import com.campushub.user.dto.UserPublicProfile;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 用户资料与头像接口；公开主页按需组合评价摘要。 */
@Tag(name = "用户")
@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final EvaluationService evaluationService;

    /** 获取当前登录用户的完整资料（读库返回最新值）。 */
    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "查询本人资料")
    public ApiResponse<UserMeResponse> getCurrentUser(@CurrentUser CurrentUserContext me, HttpServletRequest httpRequest) {
        return ApiResponse.ok(userService.getCurrentUser(me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }

    /** 编辑个人资料，支持部分更新和可选头像上传。 */
    @PutMapping(value = "/me/profile", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "编辑个人资料")
    public ApiResponse<Void> updateProfile(@CurrentUser CurrentUserContext me,
                                           @Valid @ModelAttribute UpdateProfileRequest request, HttpServletRequest httpRequest) {
        userService.updateProfile(me.getCurrentUserId(), request.getNickname(), request.getAvatar(),
                request.getCollege(), request.getContact());
        return ApiResponse.ok(RequestIdFilter.requestId(httpRequest));
    }

    /** 公开读取用户头像。 */
    @GetMapping("/{userId}/avatar")
    @Operation(summary = "读取公开头像")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "图片内容",
        content = {
            @Content(mediaType = "image/jpeg",
                schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png",
                schema = @Schema(type = "string", format = "binary"))
        })
    public ResponseEntity<Resource> getAvatar(@PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long userId) {
        StoredFileContent content = userService.loadAvatar(userId);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(content.getMimeType()))
            .contentLength(content.getFileSize())
            .body(content.getResource());
    }

    /**
     * 查看用户公开主页（公开访问）。{@code includeRating=true} 时附带评价摘要，否则为空。
     *
     * <p>公开资料经 {@link UserService}；评价摘要按需经 {@link EvaluationService} 填充，
     * 组合在 Controller 完成，用户服务不调用评价服务。
     */
    @GetMapping("/{userId}/profile")
    @Operation(summary = "查询公开资料")
    public ApiResponse<UserPublicProfile> publicProfile(
            @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long userId,
            @RequestParam(required = false, defaultValue = "false") boolean includeRating, HttpServletRequest httpRequest) {
        UserPublicProfile profile = userService.getPublicProfile(userId);
        if (includeRating) {
            RatingSummary ratingSummary = evaluationService.queryUserRatingSummary(userId);
            profile = UserPublicProfile.builder()
                    .nickname(profile.getNickname())
                    .verified(profile.isVerified())
                    .college(profile.getCollege())
                    .contact(profile.getContact())
                    .ratingSummary(ratingSummary)
                    .build();
        }
        return ApiResponse.ok(profile, RequestIdFilter.requestId(httpRequest));
    }

}
