package com.tutornet.socialcontent.platform.logging;

import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class ExecutionTraceAspect {
    private final Clock clock;
    private final ObservabilityProperties properties;
    private final PlatformEventLogger logger;

    public ExecutionTraceAspect(Clock clock, ObservabilityProperties properties, PlatformEventLogger logger) {
        this.clock = clock;
        this.properties = properties;
        this.logger = logger;
    }

    @Around("@annotation(com.tutornet.socialcontent.platform.logging.TraceExecution)")
    public Object observe(ProceedingJoinPoint joinPoint) throws Throwable {
        Instant start = clock.instant();
        try {
            Object result = joinPoint.proceed();
            log(joinPoint, start, null);
            return result;
        } catch (Throwable throwable) {
            log(joinPoint, start, throwable);
            throw throwable;
        }
    }

    private void log(ProceedingJoinPoint joinPoint, Instant start, Throwable throwable) {
        long durationMs = Duration.between(start, clock.instant()).toMillis();
        var context = RequestContextHolder.current().orElse(null);
        boolean slow = durationMs >= properties.slowMethodThreshold().toMillis();
        logger.log(new PlatformLogEvent(
                clock.instant(),
                clock.instant(),
                LogSource.BACKEND,
                throwable != null ? Level.ERROR : slow ? Level.WARN : Level.DEBUG,
                LogEventType.APPLICATION,
                "METHOD_EXECUTION",
                throwable == null ? "Method completed" : "Method failed",
                context == null ? null : context.requestId(),
                context == null ? null : context.correlationId(),
                context == null ? null : context.traceId(),
                context == null ? null : context.spanId(),
                context == null ? null : context.actorId(),
                joinPoint.getSignature().getDeclaringTypeName(),
                joinPoint.getSignature().getName(),
                durationMs,
                null,
                throwable == null ? null : throwable.getClass().getName(),
                Map.of("slow", slow)));
    }
}
