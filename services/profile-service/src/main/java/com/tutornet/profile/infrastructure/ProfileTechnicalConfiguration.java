package com.tutornet.profile.infrastructure;

import com.tutornet.profile.platform.id.IdGenerator;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.context.annotation.*;

@Configuration
public class ProfileTechnicalConfiguration {
    @Bean
    @SuppressWarnings("removal")
    com.fasterxml.jackson.databind.ObjectMapper legacyPlatformMapper() {
        return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }

    @Bean
    Supplier<UUID> profileIds(IdGenerator ids) {
        return ids::nextId;
    }
}
