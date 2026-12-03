package com.campushub.verification.dto;

import com.campushub.verification.enums.AdminHandleResult;
import com.campushub.verification.validation.ValidReviewReason;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员处理实名认证审核请求体。
 *
 * <p>契约规定：{@code result=REJECT} 时 {@code reason} 必填；{@code result=APPROVE} 时可为空。
 * 联合规则由 {@link ValidReviewReason} 校验，错误关联到 {@code reason}。
 */
@Data
@ValidReviewReason
public class AdminHandleRequest {

    @NotNull(message = "审核结果不能为空")
    private AdminHandleResult result;

    @Size(max = 200, message = "驳回原因不能超过 200 个字符")
    @Schema(description = "REJECT 时必填驳回原因，APPROVE 时可省略")
    private String reason;
}
