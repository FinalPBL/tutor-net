package com.tutornet.socialcontent.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.event.Level;

class ExecutionTraceAspectTest {

    private PlatformEventLogger mockLogger;
    private ObservabilityProperties properties;
    private Clock fixedClock;
    private ExecutionTraceAspect aspect;
    private ProceedingJoinPoint joinPoint;

    @BeforeEach
    void setUp() {
        mockLogger = mock(PlatformEventLogger.class);
        properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 4096));
        fixedClock = Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"), ZoneId.of("UTC"));
        aspect = new ExecutionTraceAspect(fixedClock, properties, mockLogger);

        joinPoint = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        when(signature.getDeclaringTypeName()).thenReturn("com.tutornet.socialcontent.SampleService");
        when(signature.getName()).thenReturn("doSomething");
        when(joinPoint.getSignature()).thenReturn(signature);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.clear();
    }

    @Test
    void testNormalExecutionTraceLogging() throws Throwable {
        RequestContextHolder.set(new RequestContext("req-1", "corr-1", "trace-1", "span-1", "actor-1", "en"));
        when(joinPoint.proceed()).thenReturn("result-value");

        Object result = aspect.observe(joinPoint);

        assertThat(result).isEqualTo("result-value");
        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(mockLogger).log(captor.capture());

        PlatformLogEvent event = captor.getValue();
        assertThat(event.level()).isEqualTo(Level.DEBUG);
        assertThat(event.message()).isEqualTo("Method completed");
        assertThat(event.requestId()).isEqualTo("req-1");
        assertThat(event.className()).isEqualTo("com.tutornet.socialcontent.SampleService");
        assertThat(event.methodName()).isEqualTo("doSomething");
    }

    @Test
    void testSlowExecutionLoggingAsWarn() throws Throwable {
        Clock advancingClock = new Clock() {
            private int count = 0;

            @Override
            public ZoneId getZone() {
                return ZoneId.of("UTC");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                if (count++ == 0) {
                    return Instant.parse("2026-01-01T12:00:00Z");
                }
                return Instant.parse("2026-01-01T12:00:01Z"); // 1000ms >= 500ms threshold
            }
        };

        ExecutionTraceAspect slowAspect = new ExecutionTraceAspect(advancingClock, properties, mockLogger);
        when(joinPoint.proceed()).thenReturn("slow-result");

        slowAspect.observe(joinPoint);

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(mockLogger).log(captor.capture());

        PlatformLogEvent event = captor.getValue();
        assertThat(event.level()).isEqualTo(Level.WARN);
        assertThat(event.durationMs()).isEqualTo(1000L);
    }

    @Test
    void testExceptionExecutionLoggingAsError() throws Throwable {
        RuntimeException expectedEx = new RuntimeException("Service failure");
        when(joinPoint.proceed()).thenThrow(expectedEx);

        assertThatThrownBy(() -> aspect.observe(joinPoint)).isEqualTo(expectedEx);

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(mockLogger).log(captor.capture());

        PlatformLogEvent event = captor.getValue();
        assertThat(event.level()).isEqualTo(Level.ERROR);
        assertThat(event.message()).isEqualTo("Method failed");
        assertThat(event.exceptionType()).isEqualTo("java.lang.RuntimeException");
    }
}
