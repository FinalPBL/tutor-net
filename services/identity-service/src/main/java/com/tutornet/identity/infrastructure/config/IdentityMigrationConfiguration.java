package com.tutornet.identity.infrastructure.config;

import java.util.Arrays;
import java.util.stream.Stream;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

@Configuration(proxyBeanMethods = false)
public class IdentityMigrationConfiguration {
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    FlywayConfigurationCustomizer identityMigrations(
            @org.springframework.beans.factory.annotation.Value("${identity.outbox.schema-enabled:false}")
                    boolean outboxSchema) {
        return config -> config.locations(Stream.concat(
                        Arrays.stream(config.getLocations()).map(Object::toString),
                        (outboxSchema
                                ? Stream.of(
                                        "classpath:db/migration/identity",
                                        "classpath:db/migration/optional/identity-outbox")
                                : Stream.of("classpath:db/migration/identity")))
                .distinct()
                .toArray(String[]::new));
    }
}
