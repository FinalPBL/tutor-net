package com.tutornet.socialcontent.platform.web;

import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import com.tutornet.socialcontent.platform.logging.LogEventType;
import com.tutornet.socialcontent.platform.logging.LogSource;
import com.tutornet.socialcontent.platform.logging.PlatformEventLogger;
import com.tutornet.socialcontent.platform.logging.PlatformLogEvent;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class HttpAccessLogFilter extends OncePerRequestFilter {
    private final Clock clock;
    private final ObservabilityProperties properties;
    private final PlatformEventLogger eventLogger;

    public HttpAccessLogFilter(Clock clock, ObservabilityProperties properties, PlatformEventLogger eventLogger) {
        this.clock = clock;
        this.properties = properties;
        this.eventLogger = eventLogger;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Instant start = clock.instant();
        Throwable failure = null;
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException | Error throwable) {
            failure = throwable;
            throw throwable;
        } finally {
            long durationMs = Duration.between(start, clock.instant()).toMillis();
            boolean slow = durationMs >= properties.slowRequestThreshold().toMillis();
            var context = RequestContextHolder.current().orElse(null);
            Level level = failure != null || response.getStatus() >= 500 ? Level.ERROR : slow ? Level.WARN : Level.INFO;
            eventLogger.log(new PlatformLogEvent(
                    start,
                    clock.instant(),
                    LogSource.BACKEND,
                    level,
                    LogEventType.HTTP,
                    "HTTP_REQUEST",
                    "HTTP request completed",
                    context == null ? null : context.requestId(),
                    context == null ? null : context.correlationId(),
                    context == null ? null : context.traceId(),
                    context == null ? null : context.spanId(),
                    context == null ? null : context.actorId(),
                    null,
                    null,
                    durationMs,
                    null,
                    failure == null ? null : failure.getClass().getName(),
                    Map.of(
                            "http.method",
                            request.getMethod(),
                            "http.path",
                            request.getRequestURI(),
                            "http.status",
                            response.getStatus(),
                            "slow",
                            slow)));
        }
    }
}
