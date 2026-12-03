package com.tutornet.identity.platform.logging;

import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.stereotype.Component;

@Component
public class PlatformEventLogger {
    private static final Logger LOG = LoggerFactory.getLogger("platform.events");
    private static final Set<String> MDC_OWNED_FIELDS = Set.of("requestId", "correlationId", "traceId", "spanId");
    private static final Set<String> RESERVED_FIELDS = Set.of(
            "@timestamp",
            "@version",
            "message",
            "logger_name",
            "thread_name",
            "level",
            "level_value",
            "source",
            "eventType",
            "action",
            "requestId",
            "correlationId",
            "traceId",
            "spanId",
            "actorId",
            "class",
            "method",
            "durationMs",
            "errorCode",
            "exceptionType");

    public void log(PlatformLogEvent event) {
        LoggingEventBuilder builder =
                switch (event.level()) {
                    case TRACE -> LOG.atTrace();
                    case DEBUG -> LOG.atDebug();
                    case INFO -> LOG.atInfo();
                    case WARN -> LOG.atWarn();
                    case ERROR -> LOG.atError();
                };
        builder.addKeyValue("source", event.source())
                .addKeyValue("eventType", event.eventType())
                .addKeyValue("action", event.action());
        addUnlessOwnedByMdc(builder, "requestId", event.requestId());
        addUnlessOwnedByMdc(builder, "correlationId", event.correlationId());
        addUnlessOwnedByMdc(builder, "traceId", event.traceId());
        addUnlessOwnedByMdc(builder, "spanId", event.spanId());
        builder.addKeyValue("actorId", event.actorId())
                .addKeyValue("class", event.className())
                .addKeyValue("method", event.methodName())
                .addKeyValue("durationMs", event.durationMs())
                .addKeyValue("errorCode", event.errorCode())
                .addKeyValue("exceptionType", event.exceptionType());
        Map<String, Object> metadata = event.metadata();
        if (metadata != null) {
            metadata.forEach((key, value) -> {
                if (key != null && !RESERVED_FIELDS.contains(key)) {
                    builder.addKeyValue(key, value);
                }
            });
        }
        builder.log(event.message());
    }

    private void addUnlessOwnedByMdc(LoggingEventBuilder builder, String key, Object value) {
        if (!MDC_OWNED_FIELDS.contains(key) || MDC.get(key) == null) {
            builder.addKeyValue(key, value);
        }
    }
}
