package com.tutornet.subscription.platform.configuration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class JacksonConfiguration {

    // Platform classes still use Jackson 2 while Spring Boot 4 auto-configures Jackson 3.
    @Bean
    @SuppressWarnings("removal")
    com.fasterxml.jackson.databind.ObjectMapper legacyPlatformMapper() {
        return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
