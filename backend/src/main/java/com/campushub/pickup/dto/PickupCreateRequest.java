package com.campushub.pickup.dto;

import org.springdoc.core.annotations.ParameterObject;

import io.swagger.v3.oas.annotations.media.Schema;

import com.campushub.pickup.RewardType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 发布代取服务的 multipart 表单文本字段（取件凭证图片 {@code pickupCredential} 不在此 DTO，
 * 由 Controller 以独立 {@code @RequestPart} 接收）。
 *
 * <p>报酬类型与积分的联合规则由 {@link ValidPickupReward} 校验，错误关联到 {@code rewardAmount}。
 *
 * <p>用 {@code @Data} 生成 getter/setter，供 Spring MVC 按 multipart 字段名绑定。
 */
@Data
@ParameterObject
@ValidPickupReward
public class PickupCreateRequest {

    /** 校区，用于大厅筛选。取值对齐契约内联枚举。 */
    @NotBlank(message = "校区不能为空")
    @Pattern(regexp = "GULOU|XIANLIN|PUKOU|SUZHOU",
            message = "校区只能为 GULOU、XIANLIN、PUKOU 或 SUZHOU")
    private String campus;

    /** 取件地点。 */
    @NotBlank(message = "取件地点不能为空")
    @Size(max = 100, message = "取件地点不能超过 100 字")
    private String pickupLocation;

    /** 送达地点。 */
    @NotBlank(message = "送达地点不能为空")
    @Size(max = 100, message = "送达地点不能超过 100 字")
    private String deliveryLocation;

    /** 物品说明。 */
    @NotBlank(message = "物品说明不能为空")
    @Size(max = 500, message = "物品说明不能超过 500 字")
    private String itemDescription;

    /** 报酬类型；非法值由 Jackson/绑定阶段拒绝。 */
    @NotNull(message = "报酬类型不能为空")
    private RewardType rewardType;

    /** 有报酬积分，范围 1-200；无报酬时为空。 */
    @DecimalMin(value = "1", message = "报酬积分不能低于 1")
    @DecimalMax(value = "200", message = "报酬积分不能高于 200")
    @Digits(integer = 3, fraction = 0, message = "报酬积分必须为整数")
    @Schema(description = "平台积分报酬；PAID 时必填，UNPAID 时省略。积分按整数结算。")
    private BigDecimal rewardAmount;

    /** 接单截止时间，必须晚于当前时间。 */
    @NotNull(message = "接单截止时间不能为空")
    @Future(message = "接单截止时间必须晚于当前时间")
    @Schema(description = "晚于当前时间的本地日期时间，不带时区偏移")
    private LocalDateTime acceptDeadline;
}
