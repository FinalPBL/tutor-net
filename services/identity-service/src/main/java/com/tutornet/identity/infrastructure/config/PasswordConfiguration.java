package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.adapter.out.security.BCryptPasswordHasher;
import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.authentication.application.PasswordService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class PasswordConfiguration {
    @Bean
    public PasswordHasher passwordHasher() {
        return new BCryptPasswordHasher();
    }

    @Bean
    public PasswordService passwordService(PasswordHasher passwordHasher, Clock clock) {
        return new PasswordService(passwordHasher, clock);
    }
}
