package com.campushub.evaluation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/** 评价表数据访问接口。基础 CRUD 由 BaseMapper 提供。 */
@Mapper
public interface EvaluationMapper extends BaseMapper<Evaluation> {
}
