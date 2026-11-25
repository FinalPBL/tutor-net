package com.tutornet.socialcontent.platform.logging;

import java.time.Instant;
import java.util.Map;
import org.slf4j.event.Level;

public record PlatformLogEvent(
        Instant timestamp,
        Instant receivedAt,
        LogSource source,
        Level level,
        LogEventType eventType,
        String action,
        String message,
        String requestId,
        String correlationId,
        String traceId,
        String spanId,
        String actorId,
        String className,
        String methodName,
        Long durationMs,
        String errorCode,
        String exceptionType,
        Map<String, Object> metadata) {}
