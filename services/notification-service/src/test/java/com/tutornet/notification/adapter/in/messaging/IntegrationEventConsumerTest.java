package com.tutornet.notification.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.tutornet.notification.application.port.in.NotificationServicePort;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.listener.DefaultErrorHandler;
import tools.jackson.databind.ObjectMapper;

class IntegrationEventConsumerTest {

    private NotificationServicePort service;
    private IntegrationEventConsumer consumer;

    @BeforeEach
    void setUp() {
        service = mock(NotificationServicePort.class);
        consumer = new IntegrationEventConsumer(new ObjectMapper(), service, mock(DefaultErrorHandler.class));
    }

    @Test
    void acceptsTheMessagingV1ProducerEnvelope() {
        UUID eventId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        UUID recipientId = UUID.randomUUID();
        String json = """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,
                 "occurredAt":"2026-12-04T00:00:00Z","producer":"messaging-service",
                 "payload":{"conversationId":"%s","messageId":"%s","senderUserId":"%s",
                            "recipientUserId":"%s","sentAt":"2026-12-04T00:00:00.123456789Z"}}
                """.formatted(eventId, conversationId, messageId, senderId, recipientId);

        consumer.consume(new ConsumerRecord<>("messaging.events.v1", 0, 0L, "key", json));

        var captured = org.mockito.ArgumentCaptor.forClass(com.tutornet.notification.domain.IncomingEvent.class);
        verify(service).receive(captured.capture());
        assertThat(captured.getValue().eventId()).isEqualTo(eventId);
        assertThat(captured.getValue().producer()).isEqualTo("messaging-service");
        assertThat(captured.getValue().payload()).containsEntry("sentAt", "2026-12-04T00:00:00.123456789Z");
    }

    @Test
    void rejectsUnsupportedVersionBeforeDispatch() {
        String json = """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":2,
                 "occurredAt":"2026-12-04T00:00:00Z","producer":"messaging-service","payload":{}}
                """.formatted(UUID.randomUUID());

        assertThatThrownBy(() -> consumer.consume(new ConsumerRecord<>("messaging.events.v1", 0, 0L, "key", json)))
                .isInstanceOf(IntegrationEventConsumer.InvalidEventException.class);
        verifyNoInteractions(service);
    }

    @Test
    void rejectsMismatchedProducerBeforeDispatch() {
        String json = """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,
                 "occurredAt":"2026-12-04T00:00:00Z","producer":"marketplace-service","payload":{}}
                """.formatted(UUID.randomUUID());

        assertThatThrownBy(() -> consumer.consume(new ConsumerRecord<>("messaging.events.v1", 0, 0L, "key", json)))
                .isInstanceOf(IntegrationEventConsumer.InvalidEventException.class);
        verifyNoInteractions(service);
    }
}
