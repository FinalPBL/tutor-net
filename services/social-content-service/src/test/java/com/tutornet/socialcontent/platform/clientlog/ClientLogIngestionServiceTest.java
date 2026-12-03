package com.tutornet.socialcontent.platform.clientlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.logging.LogSanitizer;
import com.tutornet.socialcontent.platform.logging.PlatformEventLogger;
import com.tutornet.socialcontent.platform.logging.PlatformLogEvent;
import com.tutornet.socialcontent.platform.security.CurrentActor;
import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class ClientLogIngestionServiceTest {
    @Test
    void ingestsAndSanitizesClientLogsWithActorAndServerIdentityEnrichment() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        LogSanitizer sanitizer = new LogSanitizer();
        Instant now = Instant.parse("2026-09-08T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneId.of("UTC"));
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 50, 524_288, 1024));
        CurrentActorProvider actorProvider = () -> new CurrentActor("user-42", Set.of("ROLE_USER"), true);

        ClientLogIngestionService service = new ClientLogIngestionService(
                logger, sanitizer, clock, properties, actorProvider, "payment-service", "prod");

        ClientLogEntryRequest entry = new ClientLogEntryRequest(
                Instant.parse("2026-09-08T09:59:00Z"),
                "info",
                "Button clicked",
                "click",
                Map.of("password", "secret123", "key", "val"));

        service.ingest(List.of(entry));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger).log(captor.capture());
        PlatformLogEvent event = captor.getValue();

        assertThat(event.actorId()).isEqualTo("user-42");
        assertThat(event.receivedAt()).isEqualTo(now);
        assertThat(event.metadata())
                .containsEntry("password", "***")
                .containsEntry("key", "val")
                .containsEntry("serviceName", "payment-service")
                .containsEntry("environment", "prod");
    }

    @Test
    void handlesNullMetadataWithoutThrowingOrEmittingNullMetadataValues() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        LogSanitizer sanitizer = new LogSanitizer();
        Instant now = Instant.parse("2026-09-08T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneId.of("UTC"));
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 50, 524_288, 1024));

        ClientLogIngestionService service =
                new ClientLogIngestionService(logger, sanitizer, clock, properties, null, "service-a", "test");

        service.ingest(List.of(new ClientLogEntryRequest(now, "info", "message", "action", null)));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger).log(captor.capture());
        assertThat(captor.getValue().metadata()).containsOnlyKeys("serviceName", "environment");
    }

    @Test
    void preservesNullMetadataValuesWhileEnrichingClientLogs() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        LogSanitizer sanitizer = new LogSanitizer();
        Instant now = Instant.parse("2026-09-08T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneId.of("UTC"));
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 50, 524_288, 1024));

        ClientLogIngestionService service =
                new ClientLogIngestionService(logger, sanitizer, clock, properties, null, "service-a", "test");
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("optional", null);

        service.ingest(List.of(new ClientLogEntryRequest(now, "info", "message", "action", metadata)));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger).log(captor.capture());
        assertThat(captor.getValue().metadata()).containsEntry("optional", null);
    }

    @Test
    void preservesMetadataOrderAndUnmodifiableNullValues() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        LogSanitizer sanitizer = new LogSanitizer();
        Instant now = Instant.parse("2026-09-08T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneId.of("UTC"));
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 50, 524_288, 1024));

        ClientLogIngestionService service =
                new ClientLogIngestionService(logger, sanitizer, clock, properties, null, "service-a", "test");
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("first", null);
        metadata.put("second", "value");

        service.ingest(List.of(new ClientLogEntryRequest(now, "info", "message", "action", metadata)));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger).log(captor.capture());
        Map<String, Object> eventMetadata = captor.getValue().metadata();
        assertThat(eventMetadata).containsEntry("first", null).containsEntry("second", "value");
        assertThat(eventMetadata.keySet()).containsExactly("first", "second", "serviceName", "environment");
        assertThatThrownBy(() -> eventMetadata.put("new", "value")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void handlesTimestampSanityRange() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        LogSanitizer sanitizer = new LogSanitizer();
        Instant now = Instant.parse("2026-09-08T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneId.of("UTC"));
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 50, 524_288, 1024));

        ClientLogIngestionService service =
                new ClientLogIngestionService(logger, sanitizer, clock, properties, null, "service-a", "test");

        // 1. Far past (> 7 days) -> replaced with now
        ClientLogEntryRequest farPastEntry =
                new ClientLogEntryRequest(now.minus(Duration.ofDays(8)), "info", "far past msg", "action", Map.of());

        // 2. Far future (> 5 mins) -> replaced with now
        ClientLogEntryRequest farFutureEntry = new ClientLogEntryRequest(
                now.plus(Duration.ofMinutes(10)), "info", "far future msg", "action", Map.of());

        // 3. Valid past timestamp (within 7 days) -> retained
        Instant validTs = now.minus(Duration.ofDays(2));
        ClientLogEntryRequest validEntry = new ClientLogEntryRequest(validTs, "info", "valid msg", "action", Map.of());

        service.ingest(List.of(farPastEntry, farFutureEntry, validEntry));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger, Mockito.times(3)).log(captor.capture());

        List<PlatformLogEvent> events = captor.getAllValues();
        assertThat(events.get(0).timestamp()).isEqualTo(now);
        assertThat(events.get(1).timestamp()).isEqualTo(now);
        assertThat(events.get(2).timestamp()).isEqualTo(validTs);
    }
}
