package com.tutornet.notification.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.notification.application.port.out.PushDeliveryClaim;
import com.tutornet.notification.application.port.out.PushDeliveryFailure;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.application.port.out.PushDeliveryQueuePort;
import com.tutornet.notification.application.port.out.PushDeliveryResult;
import com.tutornet.notification.domain.Notification;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PushDeliveryDispatcherTest {
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");

    @Test
    void transientProviderFailureSchedulesBoundedRetryWithoutPersistingRawError() {
        var claim = claim(1, 5);
        var queue = new FakeQueue(claim);
        PushDeliveryPort delivery = notification -> {
            throw new TransientFailure("provider failed with sensitive response detail");
        };
        var dispatcher = dispatcher(queue, delivery);

        dispatcher.dispatchBatch();

        assertThat(queue.retryAt).isEqualTo(NOW.plusSeconds(1));
        assertThat(queue.failureCode).isEqualTo("TRANSIENT_PROVIDER_FAILURE");
        assertThat(queue.deadClaims).isEmpty();
        assertThat(PushDeliveryDispatcher.retryDelay(99)).isEqualTo(java.time.Duration.ofHours(1));
    }

    @Test
    void permanentProviderFailureIsTerminalWithoutRetry() {
        var claim = claim(1, 5);
        var queue = new FakeQueue(claim);
        PushDeliveryPort delivery = notification -> {
            throw new PermanentFailure("request rejected");
        };

        dispatcher(queue, delivery).dispatchBatch();

        assertThat(queue.deadClaims).containsExactly(claim);
        assertThat(queue.failureCode).isEqualTo("PERMANENT_PROVIDER_REJECTION");
        assertThat(queue.retryAt).isNull();
    }

    @Test
    void finalTransientAttemptBecomesTerminalInsteadOfSchedulingAnotherRetry() {
        var claim = claim(5, 5);
        var queue = new FakeQueue(claim);
        PushDeliveryPort delivery = notification -> {
            throw new TransientFailure("temporary provider failure");
        };

        dispatcher(queue, delivery).dispatchBatch();

        assertThat(queue.deadClaims).containsExactly(claim);
        assertThat(queue.failureCode).isEqualTo("ATTEMPTS_EXHAUSTED");
        assertThat(queue.retryAt).isNull();
    }

    @Test
    void providerAcceptanceIsRecordedWithoutClaimingDeviceDelivery() {
        var claim = claim(1, 5);
        var queue = new FakeQueue(claim);
        PushDeliveryPort delivery = notification -> PushDeliveryResult.ACCEPTED;

        dispatcher(queue, delivery).dispatchBatch();

        assertThat(queue.acceptedClaims).containsExactly(claim);
        assertThat(queue.deadClaims).isEmpty();
        assertThat(queue.retryAt).isNull();
    }

    @Test
    void presenceSuppressionIsRecordedAsTerminalWithoutDiscardingInbox() {
        var claim = claim(1, 5);
        var queue = new FakeQueue(claim);
        PushDeliveryPort delivery = notification -> PushDeliveryResult.SUPPRESSED;

        dispatcher(queue, delivery).dispatchBatch();

        assertThat(queue.suppressedClaims).containsExactly(claim);
        assertThat(queue.acceptedClaims).isEmpty();
        assertThat(queue.deadClaims).isEmpty();
    }

    private static PushDeliveryDispatcher dispatcher(FakeQueue queue, PushDeliveryPort delivery) {
        return new PushDeliveryDispatcher(queue, delivery, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static PushDeliveryClaim claim(int attempt, int maxAttempts) {
        return new PushDeliveryClaim(UUID.randomUUID(), UUID.randomUUID(), attempt, maxAttempts, notification());
    }

    private static Notification notification() {
        return new Notification(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Notification.Type.OFFER_ACCEPTED,
                "An offer was accepted",
                "Your offer was accepted",
                java.util.Map.of(),
                "marketplace-service",
                "marketplace.offer.accepted",
                UUID.randomUUID(),
                null,
                NOW);
    }

    private static final class TransientFailure extends PushDeliveryFailure {
        private TransientFailure(String message) {
            super(message, true);
        }
    }

    private static final class PermanentFailure extends PushDeliveryFailure {
        private PermanentFailure(String message) {
            super(message, false);
        }
    }

    private static final class FakeQueue implements PushDeliveryQueuePort {
        private final ArrayDeque<PushDeliveryClaim> claims = new ArrayDeque<>();
        private final List<PushDeliveryClaim> acceptedClaims = new ArrayList<>();
        private final List<PushDeliveryClaim> deadClaims = new ArrayList<>();
        private final List<PushDeliveryClaim> suppressedClaims = new ArrayList<>();
        private Instant retryAt;
        private String failureCode;

        private FakeQueue(PushDeliveryClaim... claims) {
            this.claims.addAll(List.of(claims));
        }

        @Override
        public void enqueue(Notification notification) {}

        @Override
        public Optional<PushDeliveryClaim> claimNext(Instant now, java.time.Duration lease) {
            return Optional.ofNullable(claims.poll());
        }

        @Override
        public boolean markAccepted(PushDeliveryClaim claim, Instant at) {
            acceptedClaims.add(claim);
            return true;
        }

        @Override
        public boolean markNoDevices(PushDeliveryClaim claim, Instant at) {
            return true;
        }

        @Override
        public boolean markSuppressed(PushDeliveryClaim claim, Instant at) {
            suppressedClaims.add(claim);
            return true;
        }

        @Override
        public boolean markRetry(PushDeliveryClaim claim, Instant retryAt, String failureCode, Instant at) {
            this.retryAt = retryAt;
            this.failureCode = failureCode;
            return true;
        }

        @Override
        public boolean markDead(PushDeliveryClaim claim, String failureCode, Instant at) {
            deadClaims.add(claim);
            this.failureCode = failureCode;
            return true;
        }
    }
}
