package com.campushub.user;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserDetailsLoader implements UserDetailsService {
    private final UserMapper users;

    @Override
    public UserDetails loadUserByUsername(String username) {
        User user = users.selectByUsername(username);
        if (user == null) throw new UsernameNotFoundException("Account not found");
        return new UserPrincipal(user);
    }
}
