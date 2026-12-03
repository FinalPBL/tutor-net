package com.tutornet.notification.platform.configuration;

import com.tutornet.notification.platform.web.error.ConfigurationException;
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
        boolean kafkaEnabled = environment.getProperty("platform.messaging.kafka.enabled", Boolean.class, false);
        boolean inboxEnabled = environment.getProperty("platform.messaging.inbox.enabled", Boolean.class, false);
        if (kafkaEnabled && !inboxEnabled) {
            throw new ConfigurationException("Kafka consumers require platform.messaging.inbox.enabled=true");
        }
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
