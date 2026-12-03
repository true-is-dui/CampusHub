package com.campushub.verification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.campushub.user.enums.AuthStatus;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 实名认证提交成功响应数据。 */
@Getter
@RequiredArgsConstructor
@Schema(requiredProperties = {"authStatus"})
public class VerificationSubmitResponse {

    private final AuthStatus authStatus;
}
