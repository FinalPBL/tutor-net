package com.company.microservice.platform.clientlog;

import com.company.microservice.platform.configuration.ObservabilityProperties;
import com.company.microservice.platform.context.RequestContextHolder;
import com.company.microservice.platform.logging.LogEventType;
import com.company.microservice.platform.logging.LogSanitizer;
import com.company.microservice.platform.logging.LogSource;
import com.company.microservice.platform.logging.PlatformEventLogger;
import com.company.microservice.platform.logging.PlatformLogEvent;
import com.company.microservice.platform.security.CurrentActorProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@ConditionalOnProperty(prefix = "platform.observability.client-logging", name = "enabled", havingValue = "true")
@Service
public class ClientLogIngestionService {
    private static final Duration MAX_PAST = Duration.ofDays(7);
    private static final Duration MAX_FUTURE = Duration.ofMinutes(5);

    private final PlatformEventLogger logger;
    private final LogSanitizer sanitizer;
    private final Clock clock;
    private final ObservabilityProperties properties;
    private final CurrentActorProvider actorProvider;
    private final String serviceName;
    private final String environment;

    @Autowired
    public ClientLogIngestionService(
            PlatformEventLogger logger,
            LogSanitizer sanitizer,
            Clock clock,
            ObservabilityProperties properties,
            CurrentActorProvider actorProvider,
            @Value("${spring.application.name:microservice-template}") String serviceName,
            @Value("${platform.environment:${spring.profiles.active:local}}") String environment) {
        this.logger = logger;
        this.sanitizer = sanitizer;
        this.clock = clock;
        this.properties = properties;
        this.actorProvider = actorProvider;
        this.serviceName = serviceName;
        this.environment = environment;
    }

    public ClientLogIngestionService(
            PlatformEventLogger logger,
            LogSanitizer sanitizer,
            Clock clock,
            ObservabilityProperties properties,
            CurrentActorProvider actorProvider) {
        this(logger, sanitizer, clock, properties, actorProvider, "microservice-template", "local");
    }

    @Async("applicationTaskExecutor")
    public void ingest(List<ClientLogEntryRequest> events) {
        var context = RequestContextHolder.current().orElse(null);

        String resolvedActorId = null;
        if (actorProvider != null
                && actorProvider.current() != null
                && actorProvider.current().id() != null) {
            resolvedActorId = actorProvider.current().id();
        } else if (context != null) {
            resolvedActorId = context.actorId();
        }

        Instant now = clock.instant();
        for (ClientLogEntryRequest item : events) {
            Level level = parseLevel(item.level());
            Instant timestamp = sanitizeTimestamp(item.timestamp(), now);

            Map<String, Object> metadata = sanitizer.sanitizeMetadata(item.metadata());
            Map<String, Object> enrichedMetadata = new LinkedHashMap<>(metadata);
            enrichedMetadata.put("serviceName", serviceName);
            enrichedMetadata.put("environment", environment);
            Map<String, Object> immutableMetadata = Collections.unmodifiableMap(new LinkedHashMap<>(enrichedMetadata));

            logger.log(new PlatformLogEvent(
                    timestamp,
                    now,
                    LogSource.FRONTEND,
                    level,
                    LogEventType.CLIENT,
                    sanitizer.sanitizeText(item.action(), 80),
                    sanitizer.sanitizeText(
                            item.message(), properties.clientLogging().maxMessageLength()),
                    context == null ? null : context.requestId(),
                    context == null ? null : context.correlationId(),
                    context == null ? null : context.traceId(),
                    context == null ? null : context.spanId(),
                    resolvedActorId,
                    null,
                    null,
                    null,
                    null,
                    null,
                    immutableMetadata));
        }
    }

    private Instant sanitizeTimestamp(Instant clientTs, Instant now) {
        if (clientTs == null) {
            return now;
        }
        if (clientTs.isBefore(now.minus(MAX_PAST)) || clientTs.isAfter(now.plus(MAX_FUTURE))) {
            return now;
        }
        return clientTs;
    }

    private Level parseLevel(String value) {
        try {
            return Level.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (Exception ignored) {
            return Level.INFO;
        }
    }
}
