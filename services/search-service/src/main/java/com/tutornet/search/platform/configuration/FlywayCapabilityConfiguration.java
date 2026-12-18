package com.tutornet.search.platform.configuration;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlywayCapabilityConfiguration {

    @Bean
    @org.springframework.core.annotation.Order(0)
    public FlywayConfigurationCustomizer flywayCapabilityCustomizer(
            @Value("${platform.idempotency.enabled:false}") boolean idempotencyEnabled,
            @Value("${platform.messaging.outbox.enabled:false}") boolean outboxEnabled,
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled) {
        return configuration -> {
            List<String> locations = new ArrayList<>();
            locations.add("classpath:db/migration/core");
            locations.add("classpath:db/migration/search");
            if (idempotencyEnabled) {
                locations.add("classpath:db/migration/optional/idempotency");
            }
            if (outboxEnabled) {
                locations.add("classpath:db/migration/optional/outbox");
            }
            if (inboxEnabled) {
                locations.add("classpath:db/migration/optional/inbox");
            }
            configuration.locations(locations.toArray(new String[0]));
        };
    }
}
