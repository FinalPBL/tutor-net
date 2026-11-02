package com.tutornet.socialcontent.platform.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("platform.idempotency")
public record IdempotencyProperties(boolean enabled, Duration ttl, long maxBodyBytes, long maxResponseBytes) {
    @org.springframework.boot.context.properties.bind.ConstructorBinding
    public IdempotencyProperties {
        if (ttl == null) {
            ttl = Duration.ofHours(24);
        }
        if (maxBodyBytes <= 0) {
            maxBodyBytes = 262_144;
        }
        if (maxResponseBytes <= 0) {
            maxResponseBytes = 262_144;
        }
    }

    public IdempotencyProperties(Duration ttl, long maxBodyBytes, long maxResponseBytes) {
        this(false, ttl, maxBodyBytes, maxResponseBytes);
    }
}
