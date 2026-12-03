package com.campushub.notification.enums;

/**
 * 站内通知类型，对应 notifications.type（见 P3 数据库设计 §7.9）。
 */
public enum NotificationType {
    /** 系统通知：通用系统提示 */
    SYSTEM,
    /** 实名认证通知：认证通过/驳回 */
    VERIFICATION,
    /** 代取业务通知：被接单、完成凭证上传、确认完成 */
    PICKUP,
    /** 积分/报酬通知：积分入账、退回（如完成结款、取消退回） */
    PAYMENT,
    /** 评价通知：收到评价 */
    EVALUATION
}
