package com.campushub.notification;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 站内通知表数据访问接口。基础 CRUD 由 BaseMapper 提供。 */
@Mapper
public interface NotificationRecordMapper extends BaseMapper<NotificationRecord> {
}
