package com.campushub.point.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PointAccountMapper {

    @Insert("INSERT INTO point_accounts (user_id) VALUES (#{userId})")
    void create(Long userId);

    @Select("SELECT balance FROM point_accounts WHERE user_id = #{userId}")
    Long selectBalance(Long userId);

    @Update("UPDATE point_accounts SET balance = balance + #{delta} WHERE user_id = #{userId} AND balance >= -#{delta}")
    int addToBalance(@Param("userId") Long userId, @Param("delta") long delta);
}
