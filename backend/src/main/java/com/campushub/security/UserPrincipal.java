package com.campushub.security;

import com.campushub.security.CurrentUserContext;
import com.campushub.user.entity.User;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** 用户名密码认证所需的身份与凭据，认证成功后由框架清除密码哈希。 */
@Getter
public class UserPrincipal extends CurrentUserContext implements UserDetails, CredentialsContainer {
    private final String username;
    private String password;

    public UserPrincipal(User user) {
        super(user.getId(), user.getRole(), user.getAuthStatus());
        username = user.getUsername();
        password = user.getPasswordHash();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + getRole().name()));
    }

    @Override
    public void eraseCredentials() {
        password = null;
    }
}
