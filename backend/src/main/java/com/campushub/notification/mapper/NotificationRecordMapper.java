package com.campushub.notification.mapper;

import com.campushub.notification.entity.NotificationRecord;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface NotificationRecordMapper extends BaseMapper<NotificationRecord> {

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
