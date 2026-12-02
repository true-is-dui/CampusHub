package com.campushub.pickup;

import com.campushub.common.web.ApiResponse;
import com.campushub.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import com.campushub.common.CurrentUserContext;
import com.campushub.common.PageQuery;
import com.campushub.common.PageResult;
import com.campushub.file.StoredFileContent;
import com.campushub.pickup.dto.CompletionConfirmResult;
import com.campushub.pickup.dto.PickupAcceptResult;
import com.campushub.pickup.dto.PickupCancelRequest;
import com.campushub.pickup.dto.PickupCancelResult;
import com.campushub.pickup.dto.PickupCreateRequest;
import com.campushub.pickup.dto.PickupCreateResult;
import com.campushub.pickup.dto.PickupRequestDetail;
import com.campushub.pickup.dto.PickupRequestSummary;
import com.campushub.security.CurrentUser;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.campushub.file.ValidImage;

/** 代取发布、查询、接单、完成与取消接口。 */
@Tag(name = "代取")
@RestController
@RequestMapping("/pickup-requests")
@RequiredArgsConstructor
public class PickupController {

    private final PickupService pickupService;

    // ---------------- 发布 / 浏览 / 详情 ----------------

    /** 发布代取服务（取件凭证随表单上传）。 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "发布代取")
    public ApiResponse<PickupCreateResult> publish(@CurrentUser CurrentUserContext me,
                                                   @Valid @ModelAttribute PickupCreateRequest request,
                                                   @ValidImage @RequestPart MultipartFile pickupCredential, HttpServletRequest httpRequest) {
        return ApiResponse.ok(pickupService.publishPickup(me.getCurrentUserId(), request, pickupCredential), RequestIdFilter.requestId(httpRequest));
    }

    /** 代取大厅公开列表：仅待接单，按校区 / 报酬类型筛选。 */
    @GetMapping
    @Operation(summary = "浏览代取大厅")
    public ApiResponse<PageResult<PickupRequestSummary>> hall(
            @RequestParam(required = false) Campus campus,
            @RequestParam(required = false) RewardType rewardType,
            @Valid PageQuery pageQuery, HttpServletRequest httpRequest) {
        return ApiResponse.ok(pickupService.queryHall(campus, rewardType, pageQuery), RequestIdFilter.requestId(httpRequest));
    }

    /** 代取详情，公开访问。 */
    @GetMapping("/{pickupId}")
    @Operation(summary = "查看代取详情")
    public ApiResponse<PickupRequestDetail> detail(@PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(pickupService.queryDetail(pickupId), RequestIdFilter.requestId(httpRequest));
    }

    /** 读取取件凭证图片（仅参与者）。 */
    @GetMapping("/{pickupId}/credential")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "读取取件凭证")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "图片内容",
        content = {
            @Content(mediaType = "image/jpeg",
                schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png",
                schema = @Schema(type = "string", format = "binary"))
        })
    public ResponseEntity<Resource> credential(@CurrentUser CurrentUserContext me,
                                               @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId) {
        StoredFileContent content = pickupService.loadPickupCredential(pickupId, me.getCurrentUserId());
        return imageResponse(content);
    }

    // ---------------- 接单 / 完成 / 取消 ----------------

    /** 接单。 */
    @PostMapping("/{pickupId}/accept")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "接单")
    public ApiResponse<PickupAcceptResult> accept(@CurrentUser CurrentUserContext me,
                                                  @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(pickupService.acceptPickup(pickupId, me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }

    /** 上传完成凭证（仅接单方）。 */
    @PostMapping(value = "/{pickupId}/completion-proof",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "上传完成凭证")
    public ApiResponse<Void> uploadCompletionProof(@CurrentUser CurrentUserContext me,
                                                    @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId,
                                                    @ValidImage @RequestPart MultipartFile proofImage, HttpServletRequest httpRequest) {
        pickupService.uploadCompletionProof(pickupId, me.getCurrentUserId(), proofImage);
        return ApiResponse.ok(RequestIdFilter.requestId(httpRequest));
    }

    /** 读取完成凭证图片（仅参与者）。 */
    @GetMapping("/{pickupId}/completion-proof")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "读取完成凭证")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "图片内容",
        content = {
            @Content(mediaType = "image/jpeg",
                schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png",
                schema = @Schema(type = "string", format = "binary"))
        })
    public ResponseEntity<Resource> completionProof(@CurrentUser CurrentUserContext me,
                                                    @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId) {
        StoredFileContent content = pickupService.loadCompletionProof(pickupId, me.getCurrentUserId());
        return imageResponse(content);
    }

    /** 发布方确认完成。 */
    @PostMapping("/{pickupId}/completion-confirmation")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "确认完成并结算")
    public ApiResponse<CompletionConfirmResult> confirmComplete(@CurrentUser CurrentUserContext me,
                                                                @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId, HttpServletRequest httpRequest) {
        return ApiResponse.ok(pickupService.confirmComplete(pickupId, me.getCurrentUserId()), RequestIdFilter.requestId(httpRequest));
    }

    /** 发布方取消（请求体可选）。 */
    @PostMapping("/{pickupId}/cancel")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "取消待接单代取")
    public ApiResponse<PickupCancelResult> cancel(@CurrentUser CurrentUserContext me,
                                                  @PathVariable @jakarta.validation.constraints.Positive
            @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(
                    type = "string", pattern = "^[1-9][0-9]*$")) Long pickupId,
                                                  @Valid @RequestBody(required = false) PickupCancelRequest request, HttpServletRequest httpRequest) {
        String detail = request == null ? null : request.getReason();
        return ApiResponse.ok(pickupService.cancelPickup(pickupId, me.getCurrentUserId(), detail), RequestIdFilter.requestId(httpRequest));
    }

    private ResponseEntity<Resource> imageResponse(StoredFileContent content) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.getMimeType()))
                .contentLength(content.getFileSize())
                .body(content.getResource());
    }
}
