package com.tutornet.identity.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;

class PlatformEventLoggerTest {
    private final Logger logger = (Logger) LoggerFactory.getLogger("platform.events");
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        MDC.clear();
    }

    @Test
    void keepsMdcContextAndEventFieldsAuthoritative() {
        appender.start();
        logger.addAppender(appender);
        MDC.put("requestId", "trusted-request");
        MDC.put("correlationId", "trusted-correlation");
        MDC.put("traceId", "trusted-trace");
        MDC.put("spanId", "trusted-span");
        UUID resourceId = UUID.randomUUID();

        eventLogger()
                .log(event(Map.of(
                        "requestId", "untrusted-request",
                        "correlationId", "untrusted-correlation",
                        "actorId", "untrusted-actor",
                        "eventType", "untrusted-type",
                        "source", "untrusted-source",
                        "level", "ERROR",
                        "@timestamp", "untrusted-time",
                        "message", "untrusted-message",
                        "resourceId", resourceId)));

        ILoggingEvent logged = appender.list.getFirst();
        assertThat(logged.getMDCPropertyMap())
                .containsEntry("requestId", "trusted-request")
                .containsEntry("correlationId", "trusted-correlation")
                .containsEntry("traceId", "trusted-trace")
                .containsEntry("spanId", "trusted-span");
        assertThat(logged.getKeyValuePairs())
                .extracting(pair -> pair.key)
                .doesNotContain("requestId", "correlationId", "traceId", "spanId", "@timestamp", "level", "message");
        assertThat(valuesFor(logged, "eventType")).containsExactly(LogEventType.APPLICATION);
        assertThat(valuesFor(logged, "source")).containsExactly(LogSource.BACKEND);
        assertThat(valuesFor(logged, "actorId")).containsExactly("trusted-actor");
        assertThat(valuesFor(logged, "resourceId")).containsExactly(resourceId);
        assertThat(logged.getFormattedMessage()).isEqualTo("test event");
    }

    @Test
    void keepsEventContextAsStructuredFieldsWhenMdcIsAbsent() {
        appender.start();
        logger.addAppender(appender);

        eventLogger().log(event(Map.of("resourceId", UUID.randomUUID())));

        ILoggingEvent logged = appender.list.getFirst();
        assertThat(valuesFor(logged, "requestId")).containsExactly("request-1");
        assertThat(valuesFor(logged, "correlationId")).containsExactly("correlation-1");
        assertThat(valuesFor(logged, "traceId")).containsExactly("trace-1");
        assertThat(valuesFor(logged, "spanId")).containsExactly("span-1");
    }

    private PlatformEventLogger eventLogger() {
        return new PlatformEventLogger();
    }

    private PlatformLogEvent event(Map<String, Object> metadata) {
        return new PlatformLogEvent(
                Instant.EPOCH,
                Instant.EPOCH,
                LogSource.BACKEND,
                Level.INFO,
                LogEventType.APPLICATION,
                "TEST",
                "test event",
                "request-1",
                "correlation-1",
                "trace-1",
                "span-1",
                "trusted-actor",
                getClass().getName(),
                "test",
                1L,
                null,
                null,
                metadata);
    }

    private static List<Object> valuesFor(ILoggingEvent event, String key) {
        return event.getKeyValuePairs().stream()
                .filter(pair -> pair.key.equals(key))
                .map(pair -> pair.value)
                .toList();
    }
}
