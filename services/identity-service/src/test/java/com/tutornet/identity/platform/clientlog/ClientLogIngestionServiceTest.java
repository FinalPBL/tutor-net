package com.tutornet.identity.platform.clientlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.tutornet.identity.platform.configuration.ObservabilityProperties;
import com.tutornet.identity.platform.logging.LogSanitizer;
import com.tutornet.identity.platform.logging.PlatformEventLogger;
import com.tutornet.identity.platform.logging.PlatformLogEvent;
import com.tutornet.identity.platform.security.CurrentActor;
import com.tutornet.identity.platform.security.CurrentActorProvider;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class ClientLogIngestionServiceTest {
    @Test
    void springCreatesIngestionServiceWithConfiguredIdentity() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                .withPropertyValues(
                        "platform.observability.client-logging.enabled=true",
                        "spring.application.name=configured-service",
                        "platform.environment=test")
                .withBean(PlatformEventLogger.class, () -> logger)
                .withBean(LogSanitizer.class, LogSanitizer::new)
                .withBean(Clock.class, Clock::systemUTC)
                .withBean(ObservabilityProperties.class, () -> new ObservabilityProperties(null, null, null))
                .withBean(CurrentActorProvider.class, () -> () -> new CurrentActor(null, Set.of(), false))
                .withUserConfiguration(ClientLogIngestionService.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    context.getBean(ClientLogIngestionService.class)
                            .ingest(List.of(new ClientLogEntryRequest(null, "info", "message", "action", Map.of())));
                    ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
                    verify(logger).log(captor.capture());
                    assertThat(captor.getValue().metadata()).containsEntry("serviceName", "configured-service");
                });
    }

    @Test
    void nullMetadataValueDoesNotDiscardRemainingBatch() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        ClientLogIngestionService service = new ClientLogIngestionService(
                logger, new LogSanitizer(), Clock.systemUTC(), new ObservabilityProperties(null, null, null), null);
        Map<String, Object> metadata = new java.util.LinkedHashMap<>();
        metadata.put("optional", null);
        metadata.put("password", "do-not-log");
        service.ingest(List.of(
                new ClientLogEntryRequest(null, "info", "first", "action", metadata),
                new ClientLogEntryRequest(null, "info", "second", "action", Map.of())));
        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger, Mockito.times(2)).log(captor.capture());
        assertThat(captor.getAllValues().get(0).metadata())
                .containsEntry("optional", null)
                .containsEntry("password", "***");
        assertThat(captor.getAllValues().get(1).message()).isEqualTo("second");
    }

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
    void ignoresUnauthenticatedActorIdentity() {
        PlatformEventLogger logger = Mockito.mock(PlatformEventLogger.class);
        CurrentActorProvider actorProvider = () -> new CurrentActor("stale-actor", Set.of(), false);
        ClientLogIngestionService service = new ClientLogIngestionService(
                logger,
                new LogSanitizer(),
                Clock.systemUTC(),
                new ObservabilityProperties(null, null, null),
                actorProvider);

        service.ingest(List.of(new ClientLogEntryRequest(null, "info", "message", "action", Map.of())));

        ArgumentCaptor<PlatformLogEvent> captor = ArgumentCaptor.forClass(PlatformLogEvent.class);
        verify(logger).log(captor.capture());
        assertThat(captor.getValue().actorId()).isNull();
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
