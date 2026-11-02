package com.company.microservice.platform.configuration;

import java.util.LinkedHashSet;
import java.util.Set;
import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlywayCapabilityConfiguration {

    @Bean
    public FlywayConfigurationCustomizer flywayCapabilityCustomizer(
            @Value("${platform.idempotency.enabled:false}") boolean idempotencyEnabled,
            @Value("${platform.messaging.outbox.enabled:false}") boolean outboxEnabled,
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled) {
        return configuration -> {
            Set<String> locations = new LinkedHashSet<>();
            for (Location existingLocation : configuration.getLocations()) {
                String location = existingLocation == null ? null : existingLocation.toString();
                if (location != null && !location.isBlank()) {
                    locations.add(location);
                }
            }
            locations.add("classpath:db/migration/core");
            if (idempotencyEnabled) {
                locations.add("classpath:db/migration/optional/idempotency");
            }
            if (outboxEnabled) {
                locations.add("classpath:db/migration/optional/outbox");
            }
            if (inboxEnabled) {
                locations.add("classpath:db/migration/optional/inbox");
            }
            configuration.locations(locations.toArray(String[]::new));
        };
    }
}
