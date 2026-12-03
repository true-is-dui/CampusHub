package com.campushub.point.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 当前用户的积分余额。
 */
@Getter
@RequiredArgsConstructor
@Schema(requiredProperties = {"pointBalance"})
public class PointBalanceResponse {

    /** 当前用户的平台积分余额（>=0）。 */
    private final Long pointBalance;
}
