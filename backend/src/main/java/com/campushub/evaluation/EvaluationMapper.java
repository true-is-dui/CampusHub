package com.campushub.evaluation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import com.campushub.common.BusinessType;
import java.util.List;
@Mapper
public interface EvaluationMapper extends BaseMapper<Evaluation> {

    default List<Evaluation> selectReceivedRatings(Long userId) {
        return selectList(Wrappers.<Evaluation>lambdaQuery()
                .select(Evaluation::getRevieweeRole, Evaluation::getRatingLevel)
                .eq(Evaluation::getRevieweeId, userId));
    }

    default Page<Evaluation> selectReceivedPage(Page<Evaluation> page, Long userId) {
        return selectPage(page, Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getRevieweeId, userId).orderByDesc(Evaluation::getCreatedAt));
    }

    default Evaluation selectReceivedForPickup(Long pickupId, Long userId) {
        return selectOne(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).eq(Evaluation::getRevieweeId, userId));
    }

    default List<Evaluation> selectForPickup(Long pickupId) {
        return selectList(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).orderByAsc(Evaluation::getCreatedAt));
    }

    default long countByReviewer(Long pickupId, Long reviewerId) {
        return selectCount(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).eq(Evaluation::getReviewerId, reviewerId));
    }

}
