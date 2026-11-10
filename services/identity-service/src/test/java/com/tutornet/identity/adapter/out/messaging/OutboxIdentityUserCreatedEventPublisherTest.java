package com.tutornet.identity.adapter.out.messaging;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.identity.platform.messaging.EventEnvelope;
import com.tutornet.identity.platform.messaging.EventEnvelopeFactory;
import com.tutornet.identity.platform.persistence.outbox.OutboxService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxIdentityUserCreatedEventPublisherTest {
    private final OutboxService outbox = org.mockito.Mockito.mock(OutboxService.class);
    private final EventEnvelopeFactory envelopes = org.mockito.Mockito.mock(EventEnvelopeFactory.class);
    private final OutboxIdentityUserCreatedEventPublisher publisher =
            new OutboxIdentityUserCreatedEventPublisher(outbox, envelopes, "identity.user-events.v1");

    @Test
    void writesStableKafkaKeyAndContractEnvelopeToOutbox() {
        UUID userId = UUID.randomUUID();
        UUID causationId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        var payload = new IdentityUserCreatedPayload(userId);
        var envelope = new EventEnvelope<>(
                eventId,
                "identity.user.created",
                1,
                Instant.parse("2026-01-01T00:00:00Z"),
                "identity-service",
                null,
                null,
                causationId,
                payload);
        when(envelopes.create("identity.user.created", 1, causationId, payload)).thenReturn(envelope);

        publisher.publish(userId, causationId);

        verify(outbox).enqueue("identity.user-events.v1", userId.toString(), envelope);
    }

    @Test
    void doesNotWriteAnEventForAnInvalidUserId() {
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> publisher.publish(null, UUID.randomUUID()));

        org.mockito.Mockito.verifyNoInteractions(outbox, envelopes);
    }
}
