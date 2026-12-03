package com.campushub.verification.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.verification.entity.VerificationReview;
import com.campushub.verification.enums.ReviewStatus;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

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
                .orderByDesc(VerificationReview::getCreatedAt, VerificationReview::getId));
    }

    int updatePendingReview(@Param("review") VerificationReview review);
}
