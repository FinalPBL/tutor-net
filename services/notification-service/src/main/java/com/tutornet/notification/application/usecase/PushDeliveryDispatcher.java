package com.tutornet.notification.application.usecase;

import com.tutornet.notification.application.port.out.PushDeliveryClaim;
import com.tutornet.notification.application.port.out.PushDeliveryFailure;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.application.port.out.PushDeliveryQueuePort;
import com.tutornet.notification.application.port.out.PushDeliveryResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Claims a bounded batch and records provider acceptance separately from device delivery. */
@Component
@ConditionalOnProperty(prefix = "firebase", name = "enabled", havingValue = "true")
public class PushDeliveryDispatcher {
    private static final int BATCH_SIZE = 100;
    private static final Duration CLAIM_LEASE = Duration.ofMinutes(5);
    private static final Duration MAX_BACKOFF = Duration.ofHours(1);

    private final PushDeliveryQueuePort queue;
    private final PushDeliveryPort delivery;
    private final Clock clock;

    public PushDeliveryDispatcher(PushDeliveryQueuePort queue, PushDeliveryPort delivery, Clock clock) {
        this.queue = queue;
        this.delivery = delivery;
        this.clock = clock;
    }

    public void dispatchBatch() {
        for (int index = 0; index < BATCH_SIZE; index++) {
            Optional<PushDeliveryClaim> next = queue.claimNext(clock.instant(), CLAIM_LEASE);
            if (next.isEmpty()) return;
            dispatch(next.get());
        }
    }

    private void dispatch(PushDeliveryClaim claim) {
        Instant completedAt = clock.instant();
        try {
            PushDeliveryResult result = delivery.deliver(claim.notification());
            if (result == PushDeliveryResult.ACCEPTED) {
                queue.markAccepted(claim, completedAt);
            } else if (result == PushDeliveryResult.SUPPRESSED) {
                queue.markSuppressed(claim, completedAt);
            } else {
                queue.markNoDevices(claim, completedAt);
            }
        } catch (PushDeliveryFailure failure) {
            if (failure.retryable()) {
                retryOrFinish(claim, "TRANSIENT_PROVIDER_FAILURE", completedAt);
            } else {
                queue.markDead(claim, "PERMANENT_PROVIDER_REJECTION", completedAt);
            }
        } catch (RuntimeException failure) {
            // Do not persist provider or exception text; unexpected adapter failures are bounded retries.
            retryOrFinish(claim, "UNEXPECTED_DELIVERY_FAILURE", completedAt);
        }
    }

    private void retryOrFinish(PushDeliveryClaim claim, String failureCode, Instant at) {
        if (claim.attempt() >= claim.maxAttempts()) {
            queue.markDead(claim, "ATTEMPTS_EXHAUSTED", at);
            return;
        }
        queue.markRetry(claim, at.plus(retryDelay(claim.attempt())), failureCode, at);
    }

    static Duration retryDelay(int attempt) {
        int exponent = Math.max(0, Math.min(20, attempt - 1));
        Duration backoff = Duration.ofSeconds(1L << exponent);
        return backoff.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff;
    }
}
