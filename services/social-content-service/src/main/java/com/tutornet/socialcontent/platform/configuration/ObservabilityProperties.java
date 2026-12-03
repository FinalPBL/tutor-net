package com.tutornet.socialcontent.platform.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("platform.observability")
public record ObservabilityProperties(
        Duration slowRequestThreshold, Duration slowMethodThreshold, ClientLogging clientLogging) {

    public ObservabilityProperties {
        if (slowRequestThreshold == null) slowRequestThreshold = Duration.ofSeconds(1);
        if (slowMethodThreshold == null) slowMethodThreshold = Duration.ofMillis(500);
        if (clientLogging == null) clientLogging = new ClientLogging(false, 100, 524_288, 4096);
    }

    public record ClientLogging(boolean enabled, int maxBatchSize, long maxBodyBytes, int maxMessageLength) {}
}
