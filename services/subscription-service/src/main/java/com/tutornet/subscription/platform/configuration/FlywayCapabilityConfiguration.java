package com.tutornet.subscription.platform.configuration;

import java.util.LinkedHashSet;
import java.util.Set;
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
            String coreLocation = "classpath:db/migration/core";
            String idempotencyLocation = "classpath:db/migration/optional/idempotency";
            String outboxLocation = "classpath:db/migration/optional/outbox";
            String inboxLocation = "classpath:db/migration/optional/inbox";
            Set<String> locations = new LinkedHashSet<>();
            for (var existingLocation : configuration.getLocations()) {
                String location = existingLocation == null ? null : existingLocation.toString();
                if (location == null || location.isBlank()) {
                    continue;
                }
                if (location.equals(idempotencyLocation) && !idempotencyEnabled
                        || location.equals(outboxLocation) && !outboxEnabled
                        || location.equals(inboxLocation) && !inboxEnabled) {
                    continue;
                }
                locations.add(location);
            }
            locations.add(coreLocation);
            if (idempotencyEnabled) {
                locations.add(idempotencyLocation);
            }
            if (outboxEnabled) {
                locations.add(outboxLocation);
            }
            if (inboxEnabled) {
                locations.add(inboxLocation);
            }
            if (idempotencyEnabled || outboxEnabled || inboxEnabled) {
                // Optional V100/V200/V300 can be enabled after core V401 is already applied.
                configuration.outOfOrder(true);
            }
            configuration.locations(locations.toArray(new String[0]));
        };
    }
}
