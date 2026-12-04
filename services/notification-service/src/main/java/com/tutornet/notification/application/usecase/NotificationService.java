package com.tutornet.notification.application.usecase;

import com.tutornet.notification.application.port.in.NotificationServicePort;
import com.tutornet.notification.application.port.out.NotificationEventDeduplicator;
import com.tutornet.notification.application.port.out.NotificationRepositoryPort;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.domain.DomainException;
import com.tutornet.notification.domain.IncomingEvent;
import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.domain.NotificationRules;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService implements NotificationServicePort {

    private final NotificationRepositoryPort notifications;
    private final Optional<NotificationEventDeduplicator> eventDeduplicator;
    private final Optional<PushDeliveryPort> pushDelivery;
    private final Clock clock;
    private final Supplier<UUID> ids;

    @Autowired
    public NotificationService(
            NotificationRepositoryPort notifications,
            Optional<NotificationEventDeduplicator> eventDeduplicator,
            Optional<PushDeliveryPort> pushDelivery,
            Clock clock,
            Supplier<UUID> ids) {
        this.notifications = notifications;
        this.eventDeduplicator = eventDeduplicator;
        this.pushDelivery = pushDelivery;
        this.clock = clock;
        this.ids = ids;
    }

    public NotificationService(NotificationRepositoryPort notifications,
            Optional<NotificationEventDeduplicator> eventDeduplicator, Clock clock, Supplier<UUID> ids) {
        this(notifications, eventDeduplicator, Optional.empty(), clock, ids);
    }

    @Override
    @Transactional
    public boolean receive(IncomingEvent event) {
        return NotificationRules.forEvent(event, ids.get(), now())
                .map(notification -> eventDeduplicator
                        .map(deduplicator -> deduplicator.executeOnce(event.eventId(), () -> store(notification)))
                        .orElseGet(() -> store(notification)))
                .orElse(false);
    }

    /** A busy chat keeps one unread notification: newer messages refresh it instead of adding rows. */
    private boolean store(Notification n) {
        if (n.type() == Notification.Type.NEW_MESSAGE && notifications.refreshUnreadChat(n)) return true;
        boolean inserted = notifications.insertIfAbsent(n);
        if (inserted) pushDelivery.ifPresent(delivery -> {
            try { delivery.deliver(n); } catch (RuntimeException ignored) { /* inbox persistence remains authoritative */ }
        });
        return inserted;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> listMine(UUID userId, int page, int size) {
        if (page < 0) throw DomainException.invalid("page", "page must not be negative");
        if (size < 1 || size > 50) throw DomainException.invalid("size", "size must be between 1 and 50");
        return notifications.findByRecipient(userId, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countUnread(userId);
    }

    @Override
    @Transactional
    public void markRead(UUID userId, UUID notificationId) {
        if (!notifications.markRead(userId, notificationId, now())) {
            throw DomainException.missing("Notification not found");
        }
    }

    @Override
    @Transactional
    public void markAllRead(UUID userId) {
        notifications.markAllRead(userId, now());
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
