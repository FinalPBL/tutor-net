package com.tutornet.socialgraph.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

@Configuration(proxyBeanMethods = false)
public class SocialGraphTechnicalConfiguration {
    /** Spring Boot 4 uses Jackson 3 for MVC; inherited platform adapters still require Jackson 2. */
    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    @SuppressWarnings("removal")
    ObjectMapper legacyPlatformMapper() {
        return Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
