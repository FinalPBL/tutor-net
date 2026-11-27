package com.tutornet.socialcontent.platform.idempotency;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "platform.idempotency", name = "enabled", havingValue = "true")
public class IdempotencyStore {
    private final IdempotencyRecordRepository repository;
    private final Clock clock;

    public IdempotencyStore(IdempotencyRecordRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Claim claim(IdempotencyScope scope, String fingerprint, Duration ttl) {
        Instant now = clock.instant();
        Optional<IdempotencyRecordJpaEntity> existing = repository.findByOperationScopeAndCallerScopeAndKey(
                scope.operation(), scope.caller(), scope.key().value());
        if (existing.isPresent()) {
            return evaluateExisting(existing.get(), fingerprint, now, ttl);
        }

        UUID id = UUID.randomUUID();
        Instant expiresAt = now.plus(ttl);
        int inserted = repository.insertIfNotExists(
                id, scope.operation(), scope.caller(), scope.key().value(), fingerprint, now, expiresAt);

        if (inserted == 1) {
            return new Claim(Status.ACQUIRED, null, null, null);
        }

        Optional<IdempotencyRecordJpaEntity> concurrentRecord = repository.findByOperationScopeAndCallerScopeAndKey(
                scope.operation(), scope.caller(), scope.key().value());
        if (concurrentRecord.isPresent()) {
            return evaluateExisting(concurrentRecord.get(), fingerprint, now, ttl);
        }
        return new Claim(Status.IN_PROGRESS, null, null, null);
    }

    private Claim evaluateExisting(IdempotencyRecordJpaEntity row, String fingerprint, Instant now, Duration ttl) {
        if (!row.getExpiresAt().isAfter(now)) {
            row.setRequestFingerprint(fingerprint);
            row.setState("IN_PROGRESS");
            row.setResponseStatus(null);
            row.setResponseContentType(null);
            row.setResponseBody(null);
            row.setCreatedAt(now);
            row.setExpiresAt(now.plus(ttl));
            repository.saveAndFlush(row);
            return new Claim(Status.ACQUIRED, null, null, null);
        }
        if (!row.getRequestFingerprint().equals(fingerprint)) {
            return new Claim(
                    Status.CONFLICT, row.getResponseStatus(), row.getResponseContentType(), row.getResponseBody());
        }
        if ("COMPLETED".equals(row.getState())) {
            return new Claim(
                    Status.REPLAY, row.getResponseStatus(), row.getResponseContentType(), row.getResponseBody());
        }
        return new Claim(Status.IN_PROGRESS, null, null, null);
    }

    @Transactional
    public boolean complete(
            IdempotencyScope scope, String fingerprint, int status, String responseContentType, String responseBody) {
        return repository.completeIfInProgress(
                        scope.operation(),
                        scope.caller(),
                        scope.key().value(),
                        fingerprint,
                        status,
                        responseContentType,
                        responseBody)
                == 1;
    }

    @Transactional
    public int purgeExpired(int batchSize) {
        if (batchSize <= 0) {
            return 0;
        }
        return repository.deleteExpiredBatch(clock.instant(), batchSize);
    }

    public record Claim(Status status, Integer responseStatus, String responseContentType, String responseBody) {}

    public enum Status {
        ACQUIRED,
        IN_PROGRESS,
        REPLAY,
        CONFLICT
    }
}
