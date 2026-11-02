package com.company.microservice.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

class JacksonProductionConfigurationTest {

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class));

    @Test
    void productionJacksonSettingsCreateUtcIsoMapper() throws Exception {
        contextRunner.withPropertyValues("spring.jackson.time-zone=UTC").run(context -> {
            assertThat(context).hasSingleBean(ObjectMapper.class);
            ObjectMapper objectMapper = context.getBean(ObjectMapper.class);
            assertThat(objectMapper.serializationConfig().getTimeZone().getID()).isEqualTo("UTC");
            assertThat(objectMapper.writeValueAsString(Instant.parse("2024-01-02T03:04:05Z")))
                    .isEqualTo("\"2024-01-02T03:04:05Z\"");
        });
    }
}
