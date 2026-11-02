package com.tutornet.socialcontent.platform.configuration;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class TimeConfiguration {
    @Bean
    Clock systemUtcClock() {
        return Clock.systemUTC();
    }
}
