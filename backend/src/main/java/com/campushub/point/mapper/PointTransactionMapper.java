package com.campushub.point.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campushub.point.entity.PointTransaction;
import com.campushub.point.enums.PointTransactionType;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PointTransactionMapper extends BaseMapper<PointTransaction> {

    default Page<PointTransaction> selectUserPage(Page<PointTransaction> page, Long userId,
                                                 PointTransactionType type) {
        return selectPage(page, Wrappers.<PointTransaction>lambdaQuery()
                .eq(PointTransaction::getUserId, userId)
                .eq(type != null, PointTransaction::getType, type)
                .orderByDesc(PointTransaction::getCreatedAt, PointTransaction::getId));
    }
}
