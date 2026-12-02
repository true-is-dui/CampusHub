package com.campushub.point;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 积分余额响应，对应 {@code api_design.yaml} {@code GET /users/me/point-balance} 的 data
 * （{@code { pointBalance }}）。
 */
@Getter
@RequiredArgsConstructor
@Schema(requiredProperties = {"pointBalance"})
public class PointBalanceResponse {

    /** 当前用户的平台积分余额（>=0）。 */
    private final Long pointBalance;
}
