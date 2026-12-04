package com.campushub.evaluation.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.common.enums.BusinessType;
import com.campushub.evaluation.dto.RatingCounts;
import com.campushub.evaluation.entity.Evaluation;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface EvaluationMapper extends BaseMapper<Evaluation> {

    List<RatingCounts> selectReceivedRatingCounts(Long userId);

    default Page<Evaluation> selectReceivedPage(Page<Evaluation> page, Long userId) {
        return selectPage(page, Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getRevieweeId, userId).orderByDesc(Evaluation::getCreatedAt, Evaluation::getId));
    }

    default Evaluation selectReceivedForPickup(Long pickupId, Long userId) {
        return selectOne(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).eq(Evaluation::getRevieweeId, userId));
    }

    default List<Evaluation> selectForPickup(Long pickupId) {
        return selectList(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).orderByAsc(Evaluation::getCreatedAt, Evaluation::getId));
    }

    default Long countByReviewer(Long pickupId, Long reviewerId) {
        return selectCount(Wrappers.<Evaluation>lambdaQuery()
                .eq(Evaluation::getBusinessType, BusinessType.PICKUP_REQUEST)
                .eq(Evaluation::getBusinessId, pickupId).eq(Evaluation::getReviewerId, reviewerId));
    }
}
