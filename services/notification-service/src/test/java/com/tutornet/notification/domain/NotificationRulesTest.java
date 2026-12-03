package com.tutornet.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationRulesTest {

    private final UUID learner = UUID.randomUUID();
    private final UUID tutor = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-11-02T08:00:00Z");

    private IncomingEvent event(String type, Map<String, String> extra) {
        var payload = new java.util.HashMap<>(Map.of(
                "opportunityId", UUID.randomUUID().toString(),
                "offerId", UUID.randomUUID().toString(),
                "learnerUserId", learner.toString(),
                "tutorUserId", tutor.toString()));
        payload.putAll(extra);
        return new IncomingEvent(UUID.randomUUID(), type, "marketplace-service", payload);
    }

    private Notification only(IncomingEvent e) {
        return NotificationRules.forEvent(e, UUID.randomUUID(), now).orElseThrow();
    }

    @Test
    void offerCreatedTellsTheLearner() {
        IncomingEvent e = event("marketplace.offer.created", Map.of());
        Notification n = only(e);
        assertThat(n.recipientUserId()).isEqualTo(learner);
        assertThat(n.type()).isEqualTo(Notification.Type.OFFER_RECEIVED);
        assertThat(n.sourceEventId()).isEqualTo(e.eventId());
        assertThat(n.sourceService()).isEqualTo("marketplace-service");
        assertThat(n.data()).containsKeys("opportunityId", "offerId");
        assertThat(n.readAt()).isNull();
    }

    @Test
    void acceptedAndRejectedTellTheTutorWithTheReason() {
        assertThat(only(event("marketplace.offer.accepted", Map.of())).recipientUserId())
                .isEqualTo(tutor);
        Notification rejected = only(event("marketplace.offer.rejected", Map.of("reason", "OTHER_OFFER_ACCEPTED")));
        assertThat(rejected.recipientUserId()).isEqualTo(tutor);
        assertThat(rejected.type()).isEqualTo(Notification.Type.OFFER_REJECTED);
        assertThat(rejected.body()).contains("gia sư khác");
        assertThat(only(event("marketplace.offer.rejected", Map.of("reason", "REQUEST_CANCELLED")))
                        .body())
                .contains("hủy");
    }

    @Test
    void aSentMessageTellsTheRecipientOnlyAndKeepsNoText() {
        UUID conversation = UUID.randomUUID();
        Map<String, String> payload = new java.util.HashMap<>(Map.of(
                "conversationId", conversation.toString(),
                "messageId", UUID.randomUUID().toString(),
                "senderUserId", learner.toString(),
                "recipientUserId", tutor.toString(),
                "sentAt", now.toString()));
        payload.put("text", "private body");
        IncomingEvent e = new IncomingEvent(UUID.randomUUID(), "messaging.message.sent", "messaging-service", payload);

        Notification n = only(e);

        assertThat(n.recipientUserId()).as("never the sender").isEqualTo(tutor);
        assertThat(n.type()).isEqualTo(Notification.Type.NEW_MESSAGE);
        assertThat(n.sourceService()).isEqualTo("messaging-service");
        assertThat(n.data())
                .containsEntry("conversationId", conversation.toString())
                .containsEntry("sentAt", "2026-11-02T08:00:00.000000000Z")
                .doesNotContainKey("text");
    }

    @Test
    void otherEventsProduceNothing() {
        assertThat(NotificationRules.forEvent(
                        event("marketplace.opportunity.cancelled", Map.of()), UUID.randomUUID(), now))
                .isEmpty();
        assertThat(NotificationRules.forEvent(event("search.skills.snapshot", Map.of()), UUID.randomUUID(), now))
                .isEmpty();
    }

    @Test
    void badEventsAreRejected() {
        assertThatThrownBy(() -> only(event("marketplace.offer.created", Map.of("learnerUserId", "nope"))))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new IncomingEvent(null, "x", "p", Map.of())).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new IncomingEvent(UUID.randomUUID(), "x", " ", Map.of()))
                .isInstanceOf(DomainException.class);
    }
}
