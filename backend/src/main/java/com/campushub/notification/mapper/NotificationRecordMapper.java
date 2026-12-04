package com.campushub.notification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.notification.entity.NotificationRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface NotificationRecordMapper extends BaseMapper<NotificationRecord> {

    @Update("UPDATE notifications SET is_read = 1 WHERE id = #{notificationId} AND is_read = 0")
    int markUnreadAsRead(Long notificationId);

    default Page<NotificationRecord> selectReceivedPage(Page<NotificationRecord> page, Long userId) {
        return selectPage(page, Wrappers.<NotificationRecord>lambdaQuery()
                .eq(NotificationRecord::getReceiverId, userId)
                .orderByDesc(NotificationRecord::getCreatedAt, NotificationRecord::getId));
    }

    default long countReceived(Long userId) {
        return selectCount(Wrappers.<NotificationRecord>lambdaQuery()
                .eq(NotificationRecord::getReceiverId, userId));
    }

    default long countUnread(Long userId) {
        return selectCount(Wrappers.<NotificationRecord>lambdaQuery()
                .eq(NotificationRecord::getReceiverId, userId)
                .eq(NotificationRecord::getIsRead, false));
    }
}
