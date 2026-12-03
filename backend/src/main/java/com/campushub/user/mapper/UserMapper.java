package com.campushub.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.campushub.user.entity.User;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    default long countByUsername(String username) {
        return selectCount(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
    }

    default User selectByUsername(String username) {
        return selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
    }

    default List<User> selectBriefs(Collection<Long> userIds) {
        return selectList(Wrappers.<User>lambdaQuery()
                .select(User::getId, User::getUsername, User::getNickname).in(User::getId, userIds));
    }

    default long countByStudentId(String studentId, Long excludeUserId) {
        return selectCount(Wrappers.<User>lambdaQuery()
                .eq(User::getStudentId, studentId).ne(excludeUserId != null, User::getId, excludeUserId));
    }

    default int updateIdentity(Long userId, User identity) {
        return update(identity, Wrappers.<User>lambdaUpdate().eq(User::getId, userId));
    }

    default int updateProfile(User user) {
        return update(null, Wrappers.<User>lambdaUpdate().eq(User::getId, user.getId())
                .set(User::getNickname, user.getNickname())
                .set(User::getAvatarFileId, user.getAvatarFileId())
                .set(User::getCollege, user.getCollege())
                .set(User::getContact, user.getContact())
                .set(User::getUpdatedAt, LocalDateTime.now()));
    }

    @Select("SELECT * FROM users WHERE id = #{userId} FOR UPDATE")
    User selectForUpdate(@Param("userId") Long userId);

    int submitVerification(@Param("userId") Long userId);

    int updatePointBalance(@Param("userId") Long userId,
                           @Param("expectedBalance") long expectedBalance,
                           @Param("balanceAfter") long balanceAfter,
                           @Param("checkInDate") LocalDate checkInDate);
}
