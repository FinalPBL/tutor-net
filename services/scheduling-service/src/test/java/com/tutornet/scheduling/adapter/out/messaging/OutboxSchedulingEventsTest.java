package com.tutornet.scheduling.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.Session;
import com.tutornet.scheduling.platform.id.IdGenerator;
import com.tutornet.scheduling.platform.messaging.EventEnvelope;
import com.tutornet.scheduling.platform.messaging.EventEnvelopeFactory;
import com.tutornet.scheduling.platform.persistence.outbox.OutboxService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

class OutboxSchedulingEventsTest {
    private static final String SCHEDULING_TOPIC = "configured.scheduling.events.v1";
    private static final Instant NOW = Instant.parse("2026-12-06T00:00:00Z");

    @Test
    void availabilitySnapshotUsesSearchTopicAndPreservesEnvelopeAndEmptySnapshot() {
        UUID tutorId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        OutboxService outbox = mock(OutboxService.class);
        OutboxSchedulingEvents events = eventsWith(outbox);
        Instant startsAt = NOW.plusSeconds(3600);
        Instant endsAt = startsAt.plusSeconds(3600);
        Availability availability = new Availability(
                UUID.fromString("33333333-3333-3333-3333-333333333333"),
                tutorId,
                startsAt,
                endsAt,
                ZoneId.of("UTC"),
                Availability.Status.ACTIVE);

        events.availabilitySnapshot(tutorId, 17L, List.of());
        events.availabilitySnapshot(tutorId, 18L, List.of(availability));

        ArgumentCaptor<EventEnvelope> eventCaptor = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(outbox, org.mockito.Mockito.times(2))
                .enqueue(
                        org.mockito.ArgumentMatchers.eq("search.availability.v1"),
                        org.mockito.ArgumentMatchers.eq(tutorId.toString()),
                        eventCaptor.capture());
        assertThat(eventCaptor.getAllValues()).allSatisfy(event -> {
            assertThat(event.eventType()).isEqualTo("search.availability.snapshot");
            assertThat(event.eventVersion()).isEqualTo(1);
        });
        assertThat(eventCaptor.getAllValues().get(0).payload())
                .isEqualTo(Map.of("id", tutorId, "revision", 17L, "snapshot", Map.of("windows", List.of())));
        assertThat(eventCaptor.getAllValues().get(1).payload())
                .isEqualTo(Map.of(
                        "id",
                        tutorId,
                        "revision",
                        18L,
                        "snapshot",
                        Map.of("windows", List.of(Map.of("start", startsAt, "end", endsAt)))));
    }

    @Test
    void ordinaryAvailabilityAndSessionEventsKeepConfiguredSchedulingTopic() {
        UUID tutorId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        UUID learnerId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        Instant startsAt = NOW.plusSeconds(3600);
        Instant endsAt = startsAt.plusSeconds(3600);
        Availability availability = new Availability(
                UUID.fromString("33333333-3333-3333-3333-333333333333"),
                tutorId,
                startsAt,
                endsAt,
                ZoneId.of("UTC"),
                Availability.Status.ACTIVE);
        Session session = Session.requested(
                UUID.fromString("44444444-4444-4444-4444-444444444444"),
                UUID.fromString("55555555-5555-5555-5555-555555555555"),
                availability.id(),
                learnerId,
                tutorId,
                startsAt,
                endsAt,
                ZoneId.of("UTC"),
                NOW);
        OutboxService outbox = mock(OutboxService.class);
        OutboxSchedulingEvents events = eventsWith(outbox);

        events.availabilityPublished(availability);
        events.sessionChanged(session);

        verify(outbox)
                .enqueue(
                        org.mockito.ArgumentMatchers.eq(SCHEDULING_TOPIC),
                        org.mockito.ArgumentMatchers.eq(availability.id().toString()),
                        org.mockito.ArgumentMatchers.any(EventEnvelope.class));
        verify(outbox)
                .enqueue(
                        org.mockito.ArgumentMatchers.eq(SCHEDULING_TOPIC),
                        org.mockito.ArgumentMatchers.eq(session.id().toString()),
                        org.mockito.ArgumentMatchers.any(EventEnvelope.class));
    }

    private static OutboxSchedulingEvents eventsWith(OutboxService outbox) {
        @SuppressWarnings("unchecked")
        ObjectProvider<OutboxService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(outbox);
        IdGenerator ids = () -> UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        EventEnvelopeFactory envelopes =
                new EventEnvelopeFactory(ids, Clock.fixed(NOW, ZoneId.of("UTC")), "scheduling-service");
        return new OutboxSchedulingEvents(provider, envelopes, SCHEDULING_TOPIC);
    }
}
