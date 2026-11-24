package com.tutornet.notification.domain;

import com.tutornet.notification.domain.Notification.Type;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Which event produces which notification, for whom, with what text. Contract of the incoming events:
 * contracts/events/marketplace-service/. Event types not listed here produce nothing.
 */
public final class NotificationRules {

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
