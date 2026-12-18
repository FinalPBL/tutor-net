package com.tutornet.search.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.Location;
import org.junit.jupiter.api.Test;

class FlywayCapabilityConfigurationTest {

    @Test
    void defaultMigrationLocationsIncludeSearchMigrationsAfterCore() {
        var configuration = Flyway.configure();
        new FlywayCapabilityConfiguration()
                .flywayCapabilityCustomizer(false, false, false)
                .customize(configuration);

        assertThat(Arrays.stream(configuration.getLocations())
                        .map(Location::getDescriptor))
                .containsExactly("classpath:db/migration/core", "classpath:db/migration/search");
    }
}
