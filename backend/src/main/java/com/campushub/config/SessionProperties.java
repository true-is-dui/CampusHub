package com.campushub.config;

import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties("campushub.session")
public class SessionProperties {
    private Duration lifetime = Duration.ofDays(7);
    private boolean cookieSecure = true;
}
