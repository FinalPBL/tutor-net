package com.tutornet.search.platform.logging;

import static org.assertj.core.api.Assertions.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;

class PlatformEventLoggerTest {
    @Test
    void eventContextDoesNotCollideWithMdcInStructuredJson() {
        var logger = (Logger) LoggerFactory.getLogger("platform.events");
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            MDC.put("requestId", "request-1");
            MDC.put("correlationId", "correlation-1");
            var events = new PlatformEventLogger();
            events.log(event("request-1"));
            events.log(event("browser-request"));
            assertThat(appender.list).hasSize(2);
            for (var logged : appender.list) {
                logged.prepareForDeferredProcessing();
                var names = new ArrayList<>(logged.getMDCPropertyMap().keySet());
                logged.getKeyValuePairs().forEach(pair -> names.add(pair.key));
                assertThat(names).doesNotHaveDuplicates();
            }
            assertThat(appender.list.get(1).getKeyValuePairs()).anySatisfy(pair -> {
                assertThat(pair.key).isEqualTo("eventRequestId");
                assertThat(pair.value).isEqualTo("browser-request");
            });
        } finally {
            logger.detachAppender(appender);
            MDC.clear();
        }
    }

    private PlatformLogEvent event(String request) {
        return new PlatformLogEvent(
                Instant.now(),
                Instant.now(),
                LogSource.BACKEND,
                Level.INFO,
                LogEventType.HTTP,
                "request",
                "Search request completed",
                request,
                "correlation-1",
                null,
                null,
                null,
                null,
                null,
                1L,
                null,
                null,
                Map.of("requestId", "caller-metadata", "source", "caller-metadata"));
    }
}
