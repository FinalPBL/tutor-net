package com.tutornet.skill.platform.configuration;

import java.util.ArrayList;
import java.util.List;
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
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled,
            @Value("${skill.catalog-seed.enabled:false}") boolean catalogSeedEnabled) {
        return configuration -> {
            List<String> locations = new ArrayList<>();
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
            // Fixed starter catalog: on by default (application.yml), off in the test profile.
            if (catalogSeedEnabled) {
                locations.add("classpath:db/seed");
            }
            configuration.locations(locations.toArray(new String[0]));
        };
    }
}
