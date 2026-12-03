package com.campushub;

import com.campushub.config.JwtConfiguration;
import com.campushub.config.PropertiesConfig;
import com.campushub.user.service.AccessTokenService;
import com.campushub.user.service.impl.AccessTokenServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

class BackendApplicationTests {
    @Test
    void jwtInfrastructureLoadsWithTestSecret() {
        new ApplicationContextRunner().withUserConfiguration(JwtConfiguration.class, PropertiesConfig.class,
                AccessTokenServiceImpl.class).withPropertyValues("jwt.secret=0123456789abcdef0123456789abcdef")
                .run(context -> org.assertj.core.api.Assertions.assertThat(context)
                        .hasSingleBean(JwtDecoder.class).hasSingleBean(JwtEncoder.class)
                        .hasSingleBean(AccessTokenService.class));
    }
}
