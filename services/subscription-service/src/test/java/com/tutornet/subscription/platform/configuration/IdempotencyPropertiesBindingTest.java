package com.tutornet.subscription.platform.configuration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class IdempotencyPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BindingConfiguration.class);

    @Test
    void bindsCanonicalConstructorWhenCompatibilityConstructorExists() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=true",
                        "platform.idempotency.ttl=6h",
                        "platform.idempotency.max-body-bytes=1024",
                        "platform.idempotency.max-response-bytes=2048")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    IdempotencyProperties properties = context.getBean(IdempotencyProperties.class);
                    assertThat(properties.enabled()).isTrue();
                    assertThat(properties.ttl()).isEqualTo(Duration.ofHours(6));
                    assertThat(properties.maxBodyBytes()).isEqualTo(1024);
                    assertThat(properties.maxResponseBytes()).isEqualTo(2048);
                });
    }

    @Test
    void appliesSafeDefaultsForBlankNumericValues() {
        contextRunner
                .withPropertyValues(
                        "platform.idempotency.enabled=false",
                        "platform.idempotency.ttl=",
                        "platform.idempotency.max-body-bytes=0",
                        "platform.idempotency.max-response-bytes=-1")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    IdempotencyProperties properties = context.getBean(IdempotencyProperties.class);
                    assertThat(properties.enabled()).isFalse();
                    assertThat(properties.ttl()).isEqualTo(Duration.ofHours(24));
                    assertThat(properties.maxBodyBytes()).isEqualTo(262_144);
                    assertThat(properties.maxResponseBytes()).isEqualTo(262_144);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(IdempotencyProperties.class)
    static class BindingConfiguration {}
}
