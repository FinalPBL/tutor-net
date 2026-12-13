package com.tutornet.notification.application.port.out;

import com.tutornet.notification.domain.Notification;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** Durable, notification-owned queue for optional external push delivery. */
public interface PushDeliveryQueuePort {
    void enqueue(Notification notification);

    Optional<PushDeliveryClaim> claimNext(Instant now, Duration lease);

    boolean markAccepted(PushDeliveryClaim claim, Instant at);

    boolean markNoDevices(PushDeliveryClaim claim, Instant at);

    boolean markSuppressed(PushDeliveryClaim claim, Instant at);

    boolean markRetry(PushDeliveryClaim claim, Instant retryAt, String failureCode, Instant at);

    boolean markDead(PushDeliveryClaim claim, String failureCode, Instant at);
}
