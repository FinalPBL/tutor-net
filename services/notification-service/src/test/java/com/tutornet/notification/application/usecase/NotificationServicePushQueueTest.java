package com.tutornet.notification.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.notification.application.port.out.NotificationRepositoryPort;
import com.tutornet.notification.application.port.out.PushDeliveryQueuePort;
import com.tutornet.notification.domain.IncomingEvent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class NotificationServicePushQueueTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
    private static final UUID RECIPIENT = UUID.fromString("a9ab1e8d-9f24-4981-9dca-000000000001");
    private static final UUID EVENT = UUID.fromString("a9ab1e8d-9f24-4981-9dca-000000000002");

    @Test
    void queuesOnlyNewlyInsertedNotifications() {
        var notifications = mock(NotificationRepositoryPort.class);
        var queue = mock(PushDeliveryQueuePort.class);
        when(notifications.insertIfAbsent(any())).thenReturn(true, false);
        var service = service(notifications, queue);

        assertThat(service.receive(event())).isTrue();
        assertThat(service.receive(event())).isFalse();

        verify(queue).enqueue(any());
    }

    @Test
    void queuePersistenceFailurePropagatesSoReceiveTransactionCanRollBack() {
        var notifications = mock(NotificationRepositoryPort.class);
        var queue = mock(PushDeliveryQueuePort.class);
        when(notifications.insertIfAbsent(any())).thenReturn(true);
        org.mockito.Mockito.doThrow(new IllegalStateException("queue unavailable"))
                .when(queue)
                .enqueue(any());

        assertThatThrownBy(() -> service(notifications, queue).receive(event()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("queue unavailable");
    }

    @Test
    void refreshOfExistingUnreadChatDoesNotCreateAnotherPushJob() {
        var notifications = mock(NotificationRepositoryPort.class);
        var queue = mock(PushDeliveryQueuePort.class);
        when(notifications.refreshUnreadChat(any())).thenReturn(true);

        assertThat(service(notifications, queue)
                        .receive(new IncomingEvent(
                                EVENT,
                                "messaging.message.sent",
                                "messaging-service",
                                Map.of(
                                        "conversationId", "a9ab1e8d-9f24-4981-9dca-000000000003",
                                        "messageId", "a9ab1e8d-9f24-4981-9dca-000000000004",
                                        "senderUserId", "a9ab1e8d-9f24-4981-9dca-000000000005",
                                        "recipientUserId", RECIPIENT.toString(),
                                        "sentAt", NOW.toString()))))
                .isTrue();

        verify(queue, never()).enqueue(any());
    }

    private static NotificationService service(NotificationRepositoryPort notifications, PushDeliveryQueuePort queue) {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        Supplier<UUID> ids = () -> UUID.fromString("a9ab1e8d-9f24-4981-9dca-000000000006");
        return new NotificationService(notifications, Optional.empty(), Optional.of(queue), clock, ids);
    }

    private static IncomingEvent event() {
        return new IncomingEvent(
                EVENT,
                "marketplace.offer.accepted",
                "marketplace-service",
                Map.of("tutorUserId", RECIPIENT.toString()));
    }
}
