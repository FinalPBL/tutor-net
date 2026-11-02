package com.tutornet.skill.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SkillTechnicalConfiguration {

    @Bean
    @SuppressWarnings("removal")
    com.fasterxml.jackson.databind.ObjectMapper legacyPlatformMapper() {
        return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
