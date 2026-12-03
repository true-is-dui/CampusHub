package com.campushub.notification.dto;

import com.campushub.common.enums.BusinessType;
import com.campushub.notification.entity.NotificationRecord;
import com.campushub.notification.enums.NotificationType;
import com.campushub.notification.enums.ReadStatus;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 站内通知列表项。
 *
 * <p>不直接暴露实体：实体用 {@code Boolean read}，本 VO 按契约输出
 * {@code readStatus}（UNREAD/READ）。{@code businessType} 按契约用 {@link BusinessType}
 * 枚举（当前 MVP 唯一值 PICKUP_REQUEST），{@code businessId} 可为 null（无业务关联时）。
 */
@Getter
@Builder
@Schema(requiredProperties = {"notificationId", "type", "title", "content", "businessType", "businessId", "readStatus", "createdAt"})
public class NotificationItem {

    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long notificationId;
    private final NotificationType type;
    private final String title;
    private final String content;
    /** 关联业务类型，当前 MVP 唯一值 PICKUP_REQUEST；无关联时为 null。 */
    @Schema(nullable = true)
    private final BusinessType businessType;
    /** 关联业务主键（如 pickupId），无业务关联时为 null。 */
    @Schema(type = "string", pattern = "^[1-9][0-9]*$", nullable = true)
    @JsonSerialize(using = ToStringSerializer.class)
    private final Long businessId;
    private final ReadStatus readStatus;
    @Schema(type = "string", format = "local-date-time", description = "北京时间本地日期时间，可带小数秒")
    private final LocalDateTime createdAt;

    /** 实体 → VO，集中 read(Boolean)→readStatus、businessType→枚举 的契约映射。 */
    public static NotificationItem from(NotificationRecord record) {
        return NotificationItem.builder()
                .notificationId(record.getId())
                .type(record.getType())
                .title(record.getTitle())
                .content(record.getContent())
                .businessType(record.getBusinessType())
                .businessId(record.getBusinessId())
                .readStatus(Boolean.TRUE.equals(record.getIsRead()) ? ReadStatus.READ : ReadStatus.UNREAD)
                .createdAt(record.getCreatedAt())
                .build();
    }
}
