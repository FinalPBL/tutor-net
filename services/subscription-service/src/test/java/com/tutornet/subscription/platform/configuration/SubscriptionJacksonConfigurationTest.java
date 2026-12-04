package com.tutornet.subscription.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SubscriptionJacksonConfigurationTest {

    @Test
    void applicationDoesNotBindRemovedJackson2SerializationFeature() throws Exception {
        String application = Files.readString(Path.of("src/main/resources/application.yml"));

        assertThat(application).contains("time-zone: UTC");
        assertThat(application).doesNotContain("write-dates-as-timestamps");
    }
}
