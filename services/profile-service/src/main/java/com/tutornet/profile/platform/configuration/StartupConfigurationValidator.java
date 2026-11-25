package com.tutornet.profile.platform.configuration;

import com.tutornet.profile.platform.web.error.ConfigurationException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class StartupConfigurationValidator implements ApplicationRunner {
    private final SecurityProperties security;
    private final ObservabilityProperties observability;
    private final HttpClientProperties httpClient;
    private final IdempotencyProperties idempotency;
    private final Environment environment;

    public StartupConfigurationValidator(
            SecurityProperties security,
            ObservabilityProperties observability,
            HttpClientProperties httpClient,
            IdempotencyProperties idempotency,
            Environment environment) {
        this.security = security;
        this.observability = observability;
        this.httpClient = httpClient;
        this.idempotency = idempotency;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        requirePositive(httpClient.connectTimeout(), "platform.http-client.connect-timeout");
        requirePositive(httpClient.readTimeout(), "platform.http-client.read-timeout");
        requirePositive(observability.slowRequestThreshold(), "platform.observability.slow-request-threshold");
        requirePositive(observability.slowMethodThreshold(), "platform.observability.slow-method-threshold");
        requirePositive(
                observability.clientLogging().maxBodyBytes(), "platform.observability.client-logging.max-body-bytes");
        requirePositive(
                observability.clientLogging().maxBatchSize(), "platform.observability.client-logging.max-batch-size");
        requirePositive(
                observability.clientLogging().maxMessageLength(),
                "platform.observability.client-logging.max-message-length");
        requirePositive(idempotency.ttl(), "platform.idempotency.ttl");
        requirePositive(idempotency.maxBodyBytes(), "platform.idempotency.max-body-bytes");
        requirePositive(idempotency.maxResponseBytes(), "platform.idempotency.max-response-bytes");
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        boolean isPermitAll = security.mode() == SecurityProperties.Mode.PERMIT_ALL;
        boolean hasProd =
                activeProfiles.stream().anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("production"));

        if (isPermitAll) {
            if (hasProd
                    || activeProfiles.isEmpty()
                    || !activeProfiles.stream().allMatch(p -> p.equals("local") || p.equals("test"))) {
                throw new ConfigurationException(
                        "PERMIT_ALL security mode is restricted to exclusively local or test profiles.");
            }
        }

        boolean localOnlyProfile = !activeProfiles.isEmpty()
                && activeProfiles.stream().allMatch(p -> p.equalsIgnoreCase("local") || p.equalsIgnoreCase("test"));
        if (!localOnlyProfile) {
            requireEnabled("platform.messaging.kafka.enabled");
            requireEnabled("platform.messaging.outbox.enabled");
            validateKafkaSecurity();
        }
    }

    private void validateKafkaSecurity() {
        if (!Boolean.parseBoolean(environment.getProperty("platform.messaging.kafka.enabled", "true"))) return;
        String protocol = environment.getProperty("spring.kafka.properties.security.protocol", "");
        String mechanism = environment.getProperty("spring.kafka.properties.sasl.mechanism", "");
        String jaas = environment.getProperty("spring.kafka.properties.sasl.jaas.config", "");
        if (!"SASL_SSL".equals(protocol)) {
            throw new ConfigurationException("Production Kafka requires SASL_SSL when Kafka is enabled.");
        }
        if (!"SCRAM-SHA-256".equals(mechanism)) {
            throw new ConfigurationException("Production Kafka requires SCRAM-SHA-256 authentication.");
        }
        if (jaas.isBlank()) {
            throw new ConfigurationException("Production Kafka requires injected SASL credentials.");
        }
    }

    private void requireEnabled(String property) {
        if (!Boolean.parseBoolean(environment.getProperty(property, "true"))) {
            throw new ConfigurationException(
                    property + "=true is required in Profile environments that honor the integration contract.");
        }
    }

    private void requirePositive(Duration value, String property) {
        if (value == null || value.isZero() || value.isNegative())
            throw new ConfigurationException(property + " must be > 0");
    }

    private void requirePositive(long value, String property) {
        if (value <= 0) {
            throw new ConfigurationException(property + " must be > 0");
        }
    }
}
