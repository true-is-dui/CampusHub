package com.campushub.config;

import com.campushub.user.LoginAttemptStore;
import com.campushub.user.LoginRateLimitInterceptor;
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
