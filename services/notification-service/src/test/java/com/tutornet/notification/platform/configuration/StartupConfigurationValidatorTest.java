package com.tutornet.notification.platform.configuration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.notification.platform.web.error.ConfigurationException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class StartupConfigurationValidatorTest {
    @Test
    void rejectsKafkaConsumerWithoutInboxDeduplication() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("platform.messaging.kafka.enabled", "true")
                .withProperty("platform.messaging.inbox.enabled", "false");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Kafka consumers require platform.messaging.inbox.enabled=true");
    }

    @Test
    void rejectsPermitAllOutsideLocalAndTestProfiles() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.PERMIT_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("PERMIT_ALL security mode is restricted to exclusively local or test profiles.");
    }

    @Test
    void rejectsPermitAllWithMixedProdAndLocalProfiles() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod", "local");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.PERMIT_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("PERMIT_ALL security mode is restricted to exclusively local or test profiles.");
    }

    @Test
    void acceptsPermitAllInLocalProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("local");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.PERMIT_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatCode(() -> validator.run(null)).doesNotThrowAnyException();
    }

    @Test
    void acceptsPermitAllInTestProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("test");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.PERMIT_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatCode(() -> validator.run(null)).doesNotThrowAnyException();
    }

    @Test
    void acceptsDenyAllInProduction() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatCode(() -> validator.run(null)).doesNotThrowAnyException();
    }

    @Test
    void rejectsInvalidConnectTimeout() {
        MockEnvironment env = new MockEnvironment();
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties = new HttpClientProperties(Duration.ZERO, Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("platform.http-client.connect-timeout must be > 0");
    }

    @Test
    void rejectsInvalidReadTimeout() {
        MockEnvironment env = new MockEnvironment();
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(2), Duration.ofSeconds(-1));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("platform.http-client.read-timeout must be > 0");
    }

    @Test
    void rejectsInvalidSlowRequestThreshold() {
        MockEnvironment env = new MockEnvironment();
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ZERO,
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(2), Duration.ofSeconds(5));

        StartupConfigurationValidator validator = new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);

        assertThatThrownBy(() -> validator.run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("platform.observability.slow-request-threshold must be > 0");
    }
}
