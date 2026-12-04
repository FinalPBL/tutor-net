package com.tutornet.aimatching.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Boot 4 technical compatibility for platform consumers that still use Jackson 2. */
@Configuration
public class AiMatchingTechnicalConfiguration {
    @Bean
    @SuppressWarnings("removal")
    com.fasterxml.jackson.databind.ObjectMapper legacyPlatformMapper() {
        return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
