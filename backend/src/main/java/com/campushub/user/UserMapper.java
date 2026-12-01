package com.campushub.user;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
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

}
