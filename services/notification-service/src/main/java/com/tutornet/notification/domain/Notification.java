package com.tutornet.notification.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One inbox entry. {@code data} holds the ids the app needs to open the related screen (opportunityId, offerId,
 * ...); never chat message content.
 */
public record Notification(
        UUID id,
        UUID recipientUserId,
        Type type,
        String title,
        String body,
        Map<String, String> data,
        String sourceService,
        String sourceEventType,
        UUID sourceEventId,
        Instant readAt,
        Instant createdAt) {

    public enum Type {
        OFFER_RECEIVED,
        OFFER_ACCEPTED,
        OFFER_REJECTED,
        /** At most one unread per conversation; later messages refresh it. */
        NEW_MESSAGE
    }
}
