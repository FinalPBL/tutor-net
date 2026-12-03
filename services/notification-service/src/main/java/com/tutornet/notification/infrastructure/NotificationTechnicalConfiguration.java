package com.tutornet.notification.infrastructure;

import com.tutornet.notification.platform.id.IdGenerator;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.tutornet.notification.adapter.out.fcm.FirebaseProperties;

/** Same wiring as profile-service's ProfileTechnicalConfiguration. */
@Configuration
@EnableConfigurationProperties(FirebaseProperties.class)
public class NotificationTechnicalConfiguration {

    // Platform classes (RestClient, Kafka publisher) still take a Jackson 2 ObjectMapper; Boot 4 only
    // auto-configures Jackson 3.
    @Bean
    @SuppressWarnings("removal")
    com.fasterxml.jackson.databind.ObjectMapper legacyPlatformMapper() {
        return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }

    // Use cases cannot depend on platform (ArchUnit), so they get IdGenerator as a plain Supplier.
    @Bean
    Supplier<UUID> notificationIds(IdGenerator ids) {
        return ids::nextId;
    }
}
