package com.tutornet.socialcontent.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class LegacyJacksonConfigurationTest {
    @Test
    void bindsIdempotencyPropertiesThroughCanonicalConstructor() {
        new ApplicationContextRunner()
                .withUserConfiguration(BindingConfiguration.class)
                .withPropertyValues("platform.idempotency.enabled=false", "platform.idempotency.ttl=24h")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(IdempotencyProperties.class).enabled())
                            .isFalse();
                    assertThat(context.getBean(IdempotencyProperties.class).maxBodyBytes())
                            .isEqualTo(262_144);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(IdempotencyProperties.class)
    static class BindingConfiguration {}

    @Test
    void suppliesMapperWithIsoInstantSupport() {
        new ApplicationContextRunner()
                .withUserConfiguration(LegacyJacksonConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(ObjectMapper.class);
                    assertThat(context.getBean(ObjectMapper.class)
                                    .writeValueAsString(Instant.parse("2026-11-17T00:00:00Z")))
                            .isEqualTo("\"2026-11-17T00:00:00Z\"");
                });
    }
}
