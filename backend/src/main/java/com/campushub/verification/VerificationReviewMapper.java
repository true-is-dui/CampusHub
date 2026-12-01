package com.campushub.verification;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import java.time.LocalDateTime;

@Mapper
public interface VerificationReviewMapper extends BaseMapper<VerificationReview> {

    default long countPending(Long userId) {
        return selectCount(Wrappers.<VerificationReview>lambdaQuery()
                .eq(VerificationReview::getUserId, userId)
                .eq(VerificationReview::getStatus, ReviewStatus.PENDING));
    }

    default Page<VerificationReview> selectReviewPage(Page<VerificationReview> page, ReviewStatus status) {
        return selectPage(page, Wrappers.<VerificationReview>lambdaQuery()
                .eq(status != null, VerificationReview::getStatus, status)
                .orderByDesc(VerificationReview::getCreatedAt));
    }

    default int updatePendingReview(VerificationReview review) {
        return update(null, Wrappers.<VerificationReview>lambdaUpdate()
                .eq(VerificationReview::getId, review.getId())
                .eq(VerificationReview::getStatus, ReviewStatus.PENDING)
                .set(VerificationReview::getStatus, review.getStatus())
                .set(VerificationReview::getReviewerId, review.getReviewerId())
                .set(VerificationReview::getRejectReason, review.getRejectReason())
                .set(VerificationReview::getReviewedAt, review.getReviewedAt())
                .set(VerificationReview::getUpdatedAt, LocalDateTime.now()));
    }
}
