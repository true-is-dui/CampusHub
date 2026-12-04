package com.campushub.pickup.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.pickup.entity.PickupRequest;
import com.campushub.pickup.enums.Campus;
import com.campushub.pickup.enums.PickupParticipantRole;
import com.campushub.pickup.enums.PickupStatus;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface PickupRequestMapper extends BaseMapper<PickupRequest> {

    default Page<PickupRequest> selectHallPage(Page<PickupRequest> page, Campus campus,
                                             Boolean hasReward, LocalDateTime now) {
        return selectPage(page, Wrappers.<PickupRequest>lambdaQuery()
                .eq(PickupRequest::getStatus, PickupStatus.WAITING_ACCEPT)
                .gt(PickupRequest::getAcceptDeadline, now)
                .eq(campus != null, PickupRequest::getCampus, campus)
                .gt(Boolean.TRUE.equals(hasReward), PickupRequest::getRewardAmount, 0)
                .eq(Boolean.FALSE.equals(hasReward), PickupRequest::getRewardAmount, 0)
                .orderByDesc(PickupRequest::getCreatedAt, PickupRequest::getId));
    }

    default List<PickupRequest> selectExpiredCandidates(LocalDateTime now, int limit) {
        return selectPage(new Page<PickupRequest>(1, limit, false), Wrappers.<PickupRequest>lambdaQuery()
                .select(PickupRequest::getId)
                .eq(PickupRequest::getStatus, PickupStatus.WAITING_ACCEPT)
                .le(PickupRequest::getAcceptDeadline, now)
                .orderByAsc(PickupRequest::getAcceptDeadline, PickupRequest::getId)).getRecords();
    }

    default Page<PickupRequest> selectParticipantPage(Page<PickupRequest> page, Long userId,
                                                     PickupParticipantRole role, PickupStatus status) {
        return selectPage(page, Wrappers.<PickupRequest>lambdaQuery()
                .eq(role == PickupParticipantRole.PUBLISHER ? PickupRequest::getPublisherId : PickupRequest::getAcceptorId, userId)
                .eq(status != null, PickupRequest::getStatus, status)
                .orderByDesc(PickupRequest::getCreatedAt, PickupRequest::getId));
    }

    @Select("SELECT * FROM pickup_requests WHERE id = #{pickupId} FOR UPDATE")
    PickupRequest selectForUpdate(@Param("pickupId") Long pickupId);

    int acceptWaiting(@Param("pickup") PickupRequest pickup);

    int updateCompletionProof(@Param("pickup") PickupRequest pickup);

    int completeInProgress(@Param("pickup") PickupRequest pickup);

    int cancelWaiting(@Param("pickup") PickupRequest pickup);
}
