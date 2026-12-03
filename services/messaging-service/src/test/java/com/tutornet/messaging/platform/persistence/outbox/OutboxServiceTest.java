package com.tutornet.messaging.platform.persistence.outbox;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.messaging.platform.messaging.EventEnvelope;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxServiceTest {

    @Test
    void existingEventIdWithIdenticalImmutablePayloadIsIdempotent() {
        UUID eventId = UUID.randomUUID();
        var existing = new OutboxEventJpaEntity(
                eventId,
                "messaging.events.v1",
                "conversation-1",
                "messaging.message.sent",
                1,
                """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,"payload":{"messageId":"same"}}
                """.formatted(eventId),
                Instant.parse("2026-01-01T00:00:00Z"));
        var repository = org.mockito.Mockito.mock(OutboxEventRepository.class);
        when(repository.findById(eventId)).thenReturn(Optional.of(existing));
        var service = new OutboxService(
                repository,
                new ObjectMapper().registerModule(new JavaTimeModule()),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        var same = new EventEnvelope<>(
                eventId,
                "messaging.message.sent",
                1,
                Instant.parse("2026-01-01T00:00:00Z"),
                "messaging-service",
                null,
                null,
                null,
                Map.of("messageId", "same"));

        service.enqueue("messaging.events.v1", "conversation-1", same);

        verify(repository, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void existingEventIdWithDifferentImmutablePayloadIsRejected() {
        UUID eventId = UUID.randomUUID();
        var existing = new OutboxEventJpaEntity(
                eventId,
                "messaging.events.v1",
                "conversation-1",
                "messaging.message.sent",
                1,
                """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,"payload":{"messageId":"old"}}
                """.formatted(eventId),
                Instant.parse("2026-01-01T00:00:00Z"));
        var repository = org.mockito.Mockito.mock(OutboxEventRepository.class);
        when(repository.existsById(eventId)).thenReturn(true);
        when(repository.findById(eventId)).thenReturn(Optional.of(existing));
        var service = new OutboxService(
                repository,
                new ObjectMapper().registerModule(new JavaTimeModule()),
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        var conflicting = new EventEnvelope<>(
                eventId,
                "messaging.message.sent",
                1,
                Instant.parse("2026-01-01T00:00:00Z"),
                "messaging-service",
                null,
                null,
                null,
                Map.of("messageId", "different"));

        assertThatThrownBy(() -> service.enqueue("messaging.events.v1", "conversation-1", conflicting))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("different immutable event payload");
    }
}
