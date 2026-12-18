package com.tutornet.notification.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;

class PlatformEventLoggerTest {
    private final Logger backendLogger = (Logger) LoggerFactory.getLogger("platform.events");
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @AfterEach
    void tearDown() {
        backendLogger.detachAppender(appender);
        MDC.clear();
    }

    @Test
    void doesNotAddRequestIdTwiceWhenRequestContextAlreadySetItInMdc() {
        appender.start();
        backendLogger.addAppender(appender);
        MDC.put("requestId", "req-123");

        new PlatformEventLogger().log(event("req-123"));

        ILoggingEvent logged = appender.list.getFirst();
        List<String> structuredKeys =
                logged.getKeyValuePairs().stream().map(pair -> pair.key).toList();
        assertThat(logged.getMDCPropertyMap()).containsEntry("requestId", "req-123");
        assertThat(structuredKeys).doesNotContain("requestId");
    }

    @Test
    void doesNotDuplicateContextFieldsAlreadyPresentInMdc() {
        appender.start();
        backendLogger.addAppender(appender);
        MDC.put("correlationId", "corr-123");
        MDC.put("traceId", "trace-123");
        MDC.put("spanId", "span-123");

        PlatformLogEvent original = event("req-123");
        PlatformLogEvent withContext = new PlatformLogEvent(
                original.timestamp(),
                original.receivedAt(),
                original.source(),
                original.level(),
                original.eventType(),
                original.action(),
                original.message(),
                original.requestId(),
                "corr-123",
                "trace-123",
                "span-123",
                original.actorId(),
                original.className(),
                original.methodName(),
                original.durationMs(),
                original.errorCode(),
                original.exceptionType(),
                original.metadata());
        new PlatformEventLogger().log(withContext);

        List<String> structuredKeys = appender.list.getFirst().getKeyValuePairs().stream()
                .map(pair -> pair.key)
                .toList();
        assertThat(structuredKeys).doesNotContain("correlationId", "traceId", "spanId");
    }

    @Test
    void keepsEventRequestIdWhenMdcDoesNotContainOne() {
        appender.start();
        backendLogger.addAppender(appender);

        new PlatformEventLogger().log(event("req-event-only"));

        List<String> requestIds = appender.list.getFirst().getKeyValuePairs().stream()
                .filter(pair -> pair.key.equals("requestId"))
                .map(pair -> (String) pair.value)
                .toList();
        assertThat(requestIds).containsExactly("req-event-only");
    }

    private PlatformLogEvent event(String requestId) {
        return new PlatformLogEvent(
                Instant.parse("2026-12-18T00:00:00Z"),
                Instant.parse("2026-12-18T00:00:00Z"),
                LogSource.BACKEND,
                Level.INFO,
                LogEventType.APPLICATION,
                "TEST",
                "test event",
                requestId,
                null,
                null,
                null,
                null,
                null,
                null,
                1L,
                null,
                null,
                Map.of());
    }
}
