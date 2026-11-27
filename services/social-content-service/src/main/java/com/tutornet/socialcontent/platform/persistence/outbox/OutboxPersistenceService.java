package com.tutornet.socialcontent.platform.persistence.outbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persistence-side outbox state machine. Delivery is at-least-once: a crash after Kafka accepts a record but before
 * this service fences its published transition can produce a duplicate. */
@Service
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class OutboxPersistenceService {
    private final OutboxEventRepository repository;
    private final Clock clock;

    public OutboxPersistenceService(OutboxEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public List<OutboxEventJpaEntity> claimBatch(int batchSize, Duration leaseDuration) {
        if (batchSize <= 0 || leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative()) {
            return List.of();
        }
        Instant now = clock.instant();
        List<OutboxEventJpaEntity> events = repository.findClaimableEvents(now, batchSize);
        for (OutboxEventJpaEntity event : events) {
            event.setStatus(OutboxStatus.PROCESSING);
            event.setClaimedAt(now);
            event.setClaimToken(UUID.randomUUID());
            event.setLeaseUntil(now.plus(leaseDuration));
            event.setAttempts(event.getAttempts() + 1);
            event.setNextAttemptAt(null);
        }
        return repository.saveAll(events);
    }

    @Transactional
    public boolean markPublished(UUID id, UUID claimToken) {
        if (claimToken == null) {
            return false;
        }
        return repository.markPublishedIfClaimed(id, claimToken, OutboxStatus.PUBLISHED, clock.instant()) == 1;
    }

    @Transactional
    public boolean markFailed(UUID id, UUID claimToken, String errorMessage, int maxAttempts) {
        if (claimToken == null) {
            return false;
        }
        return repository
                .findById(id)
                .filter(event ->
                        OutboxStatus.PROCESSING.equals(event.getStatus()) && claimToken.equals(event.getClaimToken()))
                .map(event -> transitionFailure(event, claimToken, errorMessage, maxAttempts))
                .orElse(false);
    }

    private boolean transitionFailure(
            OutboxEventJpaEntity event, UUID claimToken, String errorMessage, int maxAttempts) {
        int attemptNumber = event.getAttempts();
        int effectiveMax = maxAttempts > 0 ? maxAttempts : event.getMaxAttempts();
        OutboxStatus status = attemptNumber >= effectiveMax ? OutboxStatus.DEAD : OutboxStatus.FAILED;
        Instant nextAttemptAt = null;
        if (status == OutboxStatus.FAILED) {
            long backoffMs = 1000L * (1L << Math.min(20, Math.max(0, attemptNumber - 1)));
            nextAttemptAt = clock.instant().plusMillis(backoffMs);
        }
        return repository.markFailedIfClaimed(
                        event.getId(), claimToken, status, nextAttemptAt, errorMessage, effectiveMax)
                == 1;
    }

    @Transactional
    public int recoverAbandoned(Duration leaseTimeout) {
        if (leaseTimeout == null || leaseTimeout.isZero() || leaseTimeout.isNegative()) {
            return 0;
        }
        Instant now = clock.instant();
        List<OutboxEventJpaEntity> abandoned = repository.findByStatusAndLeaseUntilBefore(OutboxStatus.PROCESSING, now);
        for (OutboxEventJpaEntity event : abandoned) {
            event.setClaimToken(null);
            event.setLeaseUntil(null);
            event.setClaimedAt(null);
            if (event.getAttempts() < event.getMaxAttempts()) {
                event.setStatus(OutboxStatus.PENDING);
                event.setNextAttemptAt(now);
            } else {
                event.setStatus(OutboxStatus.DEAD);
                event.setNextAttemptAt(null);
                if (event.getLastError() == null || event.getLastError().isBlank()) {
                    event.setLastError(
                            "Processing lease expired after maximum retry attempts (" + event.getMaxAttempts() + ")");
                }
            }
        }
        repository.saveAll(abandoned);
        return abandoned.size();
    }
}
