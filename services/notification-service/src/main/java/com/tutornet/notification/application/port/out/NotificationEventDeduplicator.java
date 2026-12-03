package com.tutornet.notification.application.port.out;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Deduplicates one incoming integration event while applying its notification side effect. */
public interface NotificationEventDeduplicator {
    boolean executeOnce(UUID eventId, BooleanSupplier action);
}
