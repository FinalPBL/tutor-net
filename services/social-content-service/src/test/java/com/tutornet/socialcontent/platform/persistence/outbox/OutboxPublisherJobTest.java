package com.tutornet.socialcontent.platform.persistence.outbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.platform.messaging.KafkaEventPublisher;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherJobTest {
    @Mock
    private OutboxPersistenceService persistenceService;

    @Mock
    private ObjectProvider<KafkaEventPublisher> kafkaPublisherProvider;

    @Mock
    private KafkaEventPublisher kafkaPublisher;

    private OutboxPublisherJob job;

    @BeforeEach
    void setUp() {
        job = new OutboxPublisherJob(persistenceService, kafkaPublisherProvider);
    }

    @Test
    void publishesOriginalStoredJsonAndFencesPublishedTransition() {
        UUID id = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        String storedJson = "{\"exact\": [1, 2], \"spacing\": true}";
        OutboxEventJpaEntity event =
                new OutboxEventJpaEntity(id, "orders", "order-123", "OrderCreated", 1, storedJson, Instant.now(), 5);
        event.setClaimToken(token);
        when(kafkaPublisherProvider.getIfAvailable()).thenReturn(kafkaPublisher);
        when(persistenceService.claimBatch(eq(100), any(Duration.class))).thenReturn(List.of(event));

        job.publishBatch();

        verify(persistenceService).recoverAbandoned(any(Duration.class));
        verify(kafkaPublisher).publishRaw("orders", "order-123", storedJson);
        verify(persistenceService).markPublished(id, token);
    }

    @Test
    void publisherFailureFencesFailedTransitionWithSameToken() {
        UUID id = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        OutboxEventJpaEntity event =
                new OutboxEventJpaEntity(id, "orders", "order-123", "OrderCreated", 1, "{}", Instant.now(), 5);
        event.setClaimToken(token);
        when(kafkaPublisherProvider.getIfAvailable()).thenReturn(kafkaPublisher);
        when(persistenceService.claimBatch(eq(100), any(Duration.class))).thenReturn(List.of(event));
        doThrow(new RuntimeException("Broker down")).when(kafkaPublisher).publishRaw(any(), any(), any());

        job.publishBatch();

        verify(persistenceService).markFailed(id, token, "Broker down", 5);
        verify(persistenceService, never()).markPublished(any(), any());
    }

    @Test
    void skipsClaimingWhenKafkaPublisherIsUnavailable() {
        when(kafkaPublisherProvider.getIfAvailable()).thenReturn(null);

        job.publishBatch();

        verify(persistenceService).recoverAbandoned(any(Duration.class));
        verify(persistenceService, never()).claimBatch(any(Integer.class), any());
    }
}
