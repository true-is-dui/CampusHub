package com.campushub.common;

import com.campushub.user.AuthStatus;
import com.campushub.user.UserRole;
import lombok.Getter;

/** Spring Security 中的业务身份，通过 AuthenticationPrincipal 注入 Controller。 */
@Getter
public class CurrentUserContext implements java.security.Principal {

    /** 当前登录用户 ID。 */
    private final Long currentUserId;

    /** 当前用户角色，用于区分普通用户与管理员（实名审核入口）。 */
    private final UserRole role;

    /** 当前用户认证状态的 Token 快照；权威校验仍以服务层读库为准。 */
    private final AuthStatus authStatus;

    /** 当前访问凭据所属的登录会话；用户名密码认证阶段尚未创建会话。 */
    private final String sessionId;

    public CurrentUserContext(Long currentUserId, UserRole role, AuthStatus authStatus) {
        this(currentUserId, role, authStatus, null);
    }

    public CurrentUserContext(Long currentUserId, UserRole role, AuthStatus authStatus, String sessionId) {
        this.currentUserId = currentUserId;
        this.role = role;
        this.authStatus = authStatus;
        this.sessionId = sessionId;
    }

    @Override
    public String getName() {
        return currentUserId.toString();
    }

    /** 是否为管理员，便于 Service 做角色判断而不散落字符串比较。 */
    public boolean isAdmin() {
        return role == UserRole.ADMIN;
    }
}
