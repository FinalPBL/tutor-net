package com.tutornet.search.platform.logging;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.stereotype.Component;

@Component
public class PlatformEventLogger {
    private static final Logger LOG = LoggerFactory.getLogger("platform.events");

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
                .addKeyValue("action", event.action())
                .addKeyValue("class", event.className())
                .addKeyValue("method", event.methodName())
                .addKeyValue("durationMs", event.durationMs())
                .addKeyValue("errorCode", event.errorCode())
                .addKeyValue("exceptionType", event.exceptionType());
        contextValue(builder, "requestId", event.requestId());
        contextValue(builder, "correlationId", event.correlationId());
        contextValue(builder, "traceId", event.traceId());
        contextValue(builder, "spanId", event.spanId());
        contextValue(builder, "actorId", event.actorId());
        Map<String, Object> metadata = event.metadata();
        if (metadata != null && !metadata.isEmpty()) builder.addKeyValue("metadata", metadata);
        builder.log(event.message());
    }

    private void contextValue(LoggingEventBuilder builder, String name, String value) {
        if (value == null) return;
        String current = MDC.get(name);
        if (current == null) builder.addKeyValue(name, value);
        else if (!current.equals(value))
            builder.addKeyValue("event" + Character.toUpperCase(name.charAt(0)) + name.substring(1), value);
    }
}
