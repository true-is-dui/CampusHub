package com.campushub.pickup;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface PickupRequestMapper extends BaseMapper<PickupRequest> {

    default Page<PickupRequest> selectHallPage(Page<PickupRequest> page, String campus,
                                             RewardType rewardType, LocalDateTime now) {
        return selectPage(page, Wrappers.<PickupRequest>lambdaQuery()
                .eq(PickupRequest::getStatus, PickupStatus.WAITING_ACCEPT)
                .gt(PickupRequest::getAcceptDeadline, now)
                .eq(campus != null, PickupRequest::getCampus, campus)
                .eq(rewardType != null, PickupRequest::getRewardType, rewardType)
                .orderByDesc(PickupRequest::getCreatedAt));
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
                .orderByDesc(PickupRequest::getCreatedAt));
    }

    default int acceptWaiting(PickupRequest pickup) {
        return update(null, Wrappers.<PickupRequest>lambdaUpdate()
                .eq(PickupRequest::getId, pickup.getId())
                .eq(PickupRequest::getStatus, PickupStatus.WAITING_ACCEPT)
                .set(PickupRequest::getStatus, PickupStatus.IN_PROGRESS)
                .set(PickupRequest::getAcceptorId, pickup.getAcceptorId())
                .set(PickupRequest::getAcceptedAt, pickup.getAcceptedAt())
                .set(PickupRequest::getUpdatedAt, LocalDateTime.now()));
    }

    default int updateCompletionProof(PickupRequest pickup) {
        return update(null, Wrappers.<PickupRequest>lambdaUpdate()
                .eq(PickupRequest::getId, pickup.getId())
                .eq(PickupRequest::getStatus, PickupStatus.IN_PROGRESS)
                .set(PickupRequest::getCompletionProofFileId, pickup.getCompletionProofFileId())
                .set(PickupRequest::getUpdatedAt, LocalDateTime.now()));
    }

    default int completeInProgress(PickupRequest pickup) {
        return update(null, Wrappers.<PickupRequest>lambdaUpdate()
                .eq(PickupRequest::getId, pickup.getId())
                .eq(PickupRequest::getStatus, PickupStatus.IN_PROGRESS)
                .set(PickupRequest::getStatus, PickupStatus.COMPLETED)
                .set(PickupRequest::getCompletedAt, pickup.getCompletedAt())
                .set(PickupRequest::getUpdatedAt, LocalDateTime.now()));
    }

    default int cancelWaiting(PickupRequest pickup) {
        return update(null, Wrappers.<PickupRequest>lambdaUpdate()
                .eq(PickupRequest::getId, pickup.getId())
                .eq(PickupRequest::getStatus, PickupStatus.WAITING_ACCEPT)
                .set(PickupRequest::getStatus, PickupStatus.CANCELLED)
                .set(PickupRequest::getCancelReason, pickup.getCancelReason())
                .set(PickupRequest::getCancelDetail, pickup.getCancelDetail())
                .set(PickupRequest::getCancelledAt, pickup.getCancelledAt())
                .set(PickupRequest::getUpdatedAt, LocalDateTime.now()));
    }
}
