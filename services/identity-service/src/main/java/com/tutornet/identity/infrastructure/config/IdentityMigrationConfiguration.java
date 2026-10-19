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
    FlywayConfigurationCustomizer identityMigrations() {
        return config -> config.locations(Stream.concat(
                        Arrays.stream(config.getLocations()).map(Object::toString),
                        Stream.of("classpath:db/migration/identity"))
                .distinct()
                .toArray(String[]::new));
    }
}
