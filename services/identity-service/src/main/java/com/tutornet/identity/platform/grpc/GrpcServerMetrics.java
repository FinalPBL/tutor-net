package com.tutornet.identity.platform.grpc;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.opentelemetry.api.trace.Span;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GrpcServerMetrics {
    private static final Logger log = LoggerFactory.getLogger(GrpcServerMetrics.class);
    private final MeterRegistry registry;
    private final Counter authorizationFailures;

    public GrpcServerMetrics(MeterRegistry registry) {
        this.registry = registry;
        authorizationFailures = Counter.builder("tutornet.grpc.server.authorization.failures")
                .description("Rejected gRPC caller identities")
                .register(registry);
    }

    public void authorizationFailure() {
        authorizationFailures.increment();
    }

    public void request(String method, String status, long durationNanos, String caller) {
        String safeMethod = method == null ? "unknown" : method;
        String safeStatus = status == null ? "UNKNOWN" : status;
        registry.counter("tutornet.grpc.server.requests", "method", safeMethod, "status", safeStatus)
                .increment();
        registry.timer("tutornet.grpc.server.duration", "method", safeMethod, "status", safeStatus)
                .record(durationNanos, TimeUnit.NANOSECONDS);
        log.info(
                "gRPC request method={} status={} duration_ms={} caller_identity={} trace_id={}",
                safeMethod,
                safeStatus,
                Duration.ofNanos(durationNanos).toMillis(),
                caller == null ? "unknown" : caller,
                Span.current().getSpanContext().getTraceId());
    }
}
