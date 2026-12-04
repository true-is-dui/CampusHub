package com.campushub.point.mapper;

import java.time.LocalDate;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PointCheckInMapper {

    @Insert("INSERT INTO point_check_ins (user_id, check_in_date) VALUES (#{userId}, #{date})")
    void insert(@Param("userId") Long userId, @Param("date") LocalDate date);
}
