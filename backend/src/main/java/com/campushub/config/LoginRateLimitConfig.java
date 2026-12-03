package com.campushub.config;

import com.campushub.security.LoginRateLimitInterceptor;
import com.campushub.user.store.LoginAttemptStore;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class LoginRateLimitConfig implements WebMvcConfigurer {
    private final LoginAttemptStore attempts;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginRateLimitInterceptor(attempts)).addPathPatterns("/auth/login");
    }
}
