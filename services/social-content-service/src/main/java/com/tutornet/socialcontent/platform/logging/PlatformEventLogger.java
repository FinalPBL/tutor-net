package com.tutornet.socialcontent.platform.logging;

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
                .addKeyValue("correlationId", event.correlationId())
                .addKeyValue("traceId", event.traceId())
                .addKeyValue("spanId", event.spanId())
                .addKeyValue("actorId", event.actorId())
                .addKeyValue("class", event.className())
                .addKeyValue("method", event.methodName())
                .addKeyValue("durationMs", event.durationMs())
                .addKeyValue("errorCode", event.errorCode())
                .addKeyValue("exceptionType", event.exceptionType());
        Map<String, Object> metadata = event.metadata();
        if (metadata != null) metadata.forEach(builder::addKeyValue);
        if (MDC.get("requestId") == null) builder.addKeyValue("requestId", event.requestId());
        builder.log(event.message());
    }
}
