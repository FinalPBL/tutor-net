package com.tutornet.identity.adapter.in.messaging;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.platform.persistence.inbox.InboxService;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class ProfileTutorVerificationConsumerTest {
    static final String TOPIC = "profile.events.v1";
    final InboxService inbox = mock(InboxService.class);
    final AccountOperations accounts = mock(AccountOperations.class);
    final ProfileTutorVerificationConsumer consumer =
            new ProfileTutorVerificationConsumer(new ObjectMapper(), inbox, accounts, TOPIC);
    final UUID user = UUID.randomUUID(), admin = UUID.randomUUID(), eventId = UUID.randomUUID();

    ProfileTutorVerificationConsumerTest() {
        when(inbox.executeOnce(any(), any(), any())).thenAnswer(call -> {
            call.<Runnable>getArgument(2).run();
            return true;
        });
    }

    static String event(UUID eventId, String type, String producer, String payload) {
        return """
            {"eventId":"%s","eventType":"%s","eventVersion":1,"occurredAt":"2026-12-03T00:00:00Z",
             "producer":"%s","payload":%s}
            """.formatted(eventId, type, producer, payload);
    }

    String decision(String status) {
        return """
            {"userId":"%s","status":"%s","decidedBy":"%s","decidedAt":"2026-12-03T00:00:00Z"}
            """.formatted(user, status, admin);
    }

    void consume(String key, String value) {
        consumer.consume(new ConsumerRecord<>(TOPIC, 0, 0, key, value));
    }

    @Test
    void verifiedAndRejectedDecisionsAreAppliedOnceThroughTheInbox() {
        consume(
                user.toString(),
                event(eventId, ProfileTutorVerificationConsumer.EVENT_TYPE, "profile-service", decision("VERIFIED")));
        verify(inbox).executeOnce(eq(ProfileTutorVerificationConsumer.INBOX_CONSUMER), eq(eventId), any());
        verify(accounts).applyTutorVerification(user, true, admin);

        UUID second = UUID.randomUUID();
        consume(
                user.toString(),
                event(second, ProfileTutorVerificationConsumer.EVENT_TYPE, "profile-service", decision("REJECTED")));
        verify(accounts).applyTutorVerification(user, false, admin);
    }

    @Test
    void duplicateEventIsNotAppliedAgain() {
        doReturn(false).when(inbox).executeOnce(any(), any(), any());
        consume(
                user.toString(),
                event(eventId, ProfileTutorVerificationConsumer.EVENT_TYPE, "profile-service", decision("VERIFIED")));
        verifyNoInteractions(accounts);
    }

    @Test
    void otherProfileEventsOnTheTopicAreIgnored() {
        consume(user.toString(), event(eventId, "profile.changed", "profile-service", "{\"userId\":\"" + user + "\"}"));
        verifyNoInteractions(inbox, accounts);
    }

    @Test
    void malformedOrForeignEventsFailForTheDeadLetterTopic() {
        String type = ProfileTutorVerificationConsumer.EVENT_TYPE;
        assertThatThrownBy(() -> consume(
                        UUID.randomUUID().toString(), event(eventId, type, "profile-service", decision("VERIFIED"))))
                .hasMessageContaining("key mismatch");
        assertThatThrownBy(() -> consume(user.toString(), event(eventId, type, "profile-service", decision("PENDING"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                        () -> consume(user.toString(), event(eventId, type, "attacker-service", decision("VERIFIED"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consume(user.toString(), "{not json")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume(new ConsumerRecord<>(
                        "other.topic",
                        0,
                        0,
                        user.toString(),
                        event(eventId, type, "profile-service", decision("VERIFIED")))))
                .isInstanceOf(IllegalArgumentException.class);
        String noAdmin =
                "{\"userId\":\"%s\",\"status\":\"VERIFIED\",\"decidedAt\":\"2026-12-03T00:00:00Z\"}".formatted(user);
        assertThatThrownBy(() -> consume(user.toString(), event(eventId, type, "profile-service", noAdmin)))
                .hasMessageContaining("decidedBy");
        verifyNoInteractions(accounts);
    }
}
