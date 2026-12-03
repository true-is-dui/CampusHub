package com.campushub.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
@Schema(requiredProperties = {"token", "expiresIn"})
public class LoginSession {
    private final String token;
    @Schema(description = "访问令牌有效期，单位为秒")
    private final long expiresIn;
}
