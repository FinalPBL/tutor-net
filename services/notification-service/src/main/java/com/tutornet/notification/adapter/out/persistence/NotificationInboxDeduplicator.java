package com.tutornet.notification.adapter.out.persistence;

import com.tutornet.notification.application.port.out.NotificationEventDeduplicator;
import com.tutornet.notification.platform.persistence.inbox.InboxService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public class NotificationInboxDeduplicator implements NotificationEventDeduplicator {
    private final InboxService inbox;

    public NotificationInboxDeduplicator(InboxService inbox) {
        this.inbox = inbox;
    }

    @Override
    public boolean executeOnce(UUID eventId, BooleanSupplier action) {
        AtomicBoolean actionSucceeded = new AtomicBoolean();
        boolean firstDelivery = inbox.executeOnce(
                "notification-service", eventId, () -> actionSucceeded.set(action.getAsBoolean()));
        return firstDelivery && actionSucceeded.get();
    }
}
