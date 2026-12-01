package com.campushub.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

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

    default int submitVerification(Long userId) {
        return update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId)
                .in(User::getAuthStatus, AuthStatus.UNVERIFIED, AuthStatus.REJECTED)
                .set(User::getAuthStatus, AuthStatus.REVIEWING)
                .set(User::getUpdatedAt, LocalDateTime.now()));
    }

    default int updatePointBalance(Long userId, long expectedBalance,
                                   long balanceAfter, LocalDate checkInDate) {
        return update(null, Wrappers.<User>lambdaUpdate()
                .eq(User::getId, userId).eq(User::getPointBalance, expectedBalance)
                .and(checkInDate != null, query -> query.isNull(User::getLastCheckInDate)
                        .or().ne(User::getLastCheckInDate, checkInDate))
                .set(User::getPointBalance, balanceAfter)
                .set(checkInDate != null, User::getLastCheckInDate, checkInDate)
                .set(User::getUpdatedAt, LocalDateTime.now()));
    }
}
