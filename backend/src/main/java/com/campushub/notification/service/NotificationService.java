package com.campushub.notification.service;

import com.campushub.common.enums.BusinessType;
import com.campushub.common.page.PageQuery;
import com.campushub.common.page.PageResult;
import com.campushub.notification.dto.NotificationItem;
import com.campushub.notification.dto.NotificationUpdate;
import com.campushub.notification.enums.NotificationType;

/**
 * 站内通知服务，由业务模块发布通知请求，提供通知查询与已读操作。
 */
public interface NotificationService {

    /**
     * 在调用方的业务事务内发布通知请求，成功提交后尝试独立保存通知。
     * 保存失败记录日志，已提交的业务结果保留。
     *
     * @param receiverId   接收人用户 ID
     * @param type         通知类型
     * @param title        标题
     * @param content      内容
     * @param businessType 关联业务类型（如 PICKUP_REQUEST），可为 null
     * @param businessId   关联业务主键（如 pickupId），可为 null
     */
    void createNotice(Long receiverId, NotificationType type, String title, String content,
                      BusinessType businessType, Long businessId);

    /** 分页查询当前用户的通知，按创建时间倒序。 */
    PageResult<NotificationItem> queryMyNotices(Long userId, PageQuery pageQuery);

    /** 查询推送所需的通知内容与当前计数。 */
    NotificationUpdate queryUpdate(Long userId, Long notificationId);

    /** 查询当前用户的未读通知数量。 */
    long countUnread(Long userId);

    /**
     * 将指定通知标记为已读。仅接收者本人可操作。
     *
     * @throws com.campushub.common.error.BusinessException 通知不存在（404）或非接收者（403）
     */
    void markRead(Long notificationId, Long userId);
}
