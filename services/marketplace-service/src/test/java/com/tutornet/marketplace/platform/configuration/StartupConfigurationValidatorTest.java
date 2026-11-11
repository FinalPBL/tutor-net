package com.tutornet.marketplace.platform.configuration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.marketplace.platform.web.error.ConfigurationException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class StartupConfigurationValidatorTest {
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
    void rejectsPlaintextKafkaWhenEnabledInProduction() {
        MockEnvironment env = validEnvironment("prod");
        env.setProperty("platform.messaging.kafka.enabled", "true");
        env.setProperty("spring.kafka.properties.security.protocol", "PLAINTEXT");
        assertThatThrownBy(() -> validator(env).run(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("SASL_SSL");
    }

    @Test
    void acceptsScramSslKafkaWhenEnabledInProduction() {
        MockEnvironment env = validEnvironment("production");
        env.setProperty("platform.messaging.kafka.enabled", "true");
        env.setProperty("spring.kafka.properties.security.protocol", "SASL_SSL");
        env.setProperty("spring.kafka.properties.sasl.mechanism", "SCRAM-SHA-256");
        env.setProperty("spring.kafka.properties.sasl.jaas.config", "injected-jaas-config");
        assertThatCode(() -> validator(env).run(null)).doesNotThrowAnyException();
    }

    private static MockEnvironment validEnvironment(String profile) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profile);
        return env;
    }

    private static StartupConfigurationValidator validator(MockEnvironment env) {
        SecurityProperties securityProperties =
                new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false, null, null);
        ObservabilityProperties observabilityProperties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        IdempotencyProperties idempotencyProperties = new IdempotencyProperties(Duration.ofHours(24), 262_144, 262_144);
        HttpClientProperties httpClientProperties =
                new HttpClientProperties(Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new StartupConfigurationValidator(
                securityProperties, observabilityProperties, httpClientProperties, idempotencyProperties, env);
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
