package com.campushub.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class NotificationStreamConfig {
    @Bean
    ThreadPoolTaskExecutor notificationDispatcher() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("notification-dispatch-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(128);
        return executor;
    }

    @Bean
    ThreadPoolTaskExecutor notificationSender() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("notification-sse-");
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(128);
        return executor;
    }

    @Bean
    WebMvcConfigurer notificationStreaming(@Qualifier("notificationSender") ThreadPoolTaskExecutor sender) {
        return new WebMvcConfigurer() {
            @Override
            public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
                configurer.setTaskExecutor(sender);
            }
        };
    }
}
