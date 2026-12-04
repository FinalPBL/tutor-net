package com.tutornet.marketplace.platform.configuration;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FlywayCapabilityConfiguration {

    @Bean
    public FlywayConfigurationCustomizer flywayCapabilityCustomizer(
            DataSource dataSource,
            @Value("${platform.idempotency.enabled:false}") boolean idempotencyEnabled,
            @Value("${platform.messaging.outbox.enabled:false}") boolean outboxEnabled,
            @Value("${platform.messaging.inbox.enabled:false}") boolean inboxEnabled) {
        return configuration -> {
            List<String> locations = new ArrayList<>();
            locations.add("classpath:db/migration/core");
            if (idempotencyEnabled) {
                locations.add("classpath:db/migration/optional/idempotency");
            }
            if (outboxEnabled) {
                // V200 predates the current V401+ core range. Keep its location only for databases
                // that already applied it; new or partially migrated databases use the forward V406.
                if (legacyOutboxMigrationWasApplied(dataSource))
                    locations.add("classpath:db/migration/optional/outbox");
                locations.add("classpath:db/migration/optional/outbox-forward");
            }
            if (inboxEnabled) {
                locations.add("classpath:db/migration/optional/inbox");
            }
            configuration.locations(locations.toArray(new String[0]));
        };
    }

    private static boolean legacyOutboxMigrationWasApplied(DataSource dataSource) {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement(
                        "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema=current_schema()"
                                + " AND table_name='flyway_schema_history')")) {
            try (var result = statement.executeQuery()) {
                if (!result.next() || !result.getBoolean(1)) return false;
            }
            try (var version = connection.prepareStatement(
                    "SELECT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version='200' AND success=true)")) {
                try (var result = version.executeQuery()) {
                    return result.next() && result.getBoolean(1);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not inspect Flyway history before configuring outbox migrations", e);
        }
    }
}
