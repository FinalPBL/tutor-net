package com.tutornet.notification.domain;

import com.tutornet.notification.domain.Notification.Type;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Which event produces which notification, for whom, with what text. Contracts of the incoming events:
 * contracts/events/marketplace-service/ and contracts/events/messaging-service/. Event types not listed here
 * produce nothing.
 */
public final class NotificationRules {

    private static final DateTimeFormatter SOURCE_TIME =
            new DateTimeFormatterBuilder().appendInstant(9).toFormatter();

    private NotificationRules() {}

    public static Optional<Notification> forEvent(IncomingEvent event, UUID id, Instant now) {
        return switch (event.eventType()) {
            case "marketplace.offer.created" ->
                of(
                        event,
                        id,
                        now,
                        "learnerUserId",
                        Type.OFFER_RECEIVED,
                        "Bạn có đề nghị dạy mới",
                        "Một gia sư vừa ứng tuyển vào yêu cầu của bạn.");
            case "marketplace.offer.accepted" ->
                of(
                        event,
                        id,
                        now,
                        "tutorUserId",
                        Type.OFFER_ACCEPTED,
                        "Đề nghị của bạn đã được chấp nhận",
                        "Học viên đã chọn bạn. Hai bạn có thể bắt đầu nhắn tin.");
            case "marketplace.offer.rejected" ->
                of(
                        event,
                        id,
                        now,
                        "tutorUserId",
                        Type.OFFER_REJECTED,
                        "Đề nghị của bạn không được chọn",
                        rejectedBody(event.payload().get("reason")));
            // The event carries ids only; the text is read in the chat, never stored here.
            case "messaging.message.sent" -> message(event, id, now);
            // opportunity.cancelled: the tutors who applied already get offer.rejected (REQUEST_CANCELLED).
            default -> Optional.empty();
        };
    }

    private static String rejectedBody(String reason) {
        return switch (reason == null ? "" : reason) {
            case "OTHER_OFFER_ACCEPTED" -> "Học viên đã chọn một gia sư khác.";
            case "REQUEST_CANCELLED" -> "Học viên đã hủy yêu cầu này.";
            default -> "Học viên đã từ chối đề nghị của bạn.";
        };
    }

    private static Optional<Notification> message(IncomingEvent event, UUID id, Instant now) {
        Map<String, String> payload = event.payload();
        UUID conversationId = uuid(payload, "conversationId");
        UUID messageId = uuid(payload, "messageId");
        UUID senderUserId = uuid(payload, "senderUserId");
        UUID recipientUserId = uuid(payload, "recipientUserId");
        Instant sentAt;
        try {
            sentAt = Instant.parse(payload.get("sentAt"));
        } catch (DateTimeException | NullPointerException error) {
            throw DomainException.invalid("sentAt", "sentAt must be an ISO-8601 instant");
        }
        Map<String, String> safePayload = new LinkedHashMap<>();
        safePayload.put("conversationId", conversationId.toString());
        safePayload.put("messageId", messageId.toString());
        safePayload.put("senderUserId", senderUserId.toString());
        safePayload.put("recipientUserId", recipientUserId.toString());
        safePayload.put("sentAt", SOURCE_TIME.format(sentAt));
        return Optional.of(new Notification(
                id,
                recipientUserId,
                Type.NEW_MESSAGE,
                "Bạn có tin nhắn mới",
                "Mở cuộc trò chuyện để đọc tin nhắn.",
                safePayload,
                event.producer(),
                event.eventType(),
                event.eventId(),
                null,
                now));
    }

    private static UUID uuid(Map<String, String> payload, String field) {
        try {
            return UUID.fromString(payload.get(field));
        } catch (RuntimeException error) {
            throw DomainException.invalid(field, field + " must be a UUID");
        }
    }

    private static Optional<Notification> of(
            IncomingEvent event, UUID id, Instant now, String recipientField, Type type, String title, String body) {
        return Optional.of(new Notification(
                id,
                event.userId(recipientField),
                type,
                title,
                body,
                event.payload(),
                event.producer(),
                event.eventType(),
                event.eventId(),
                null,
                now));
    }
}
