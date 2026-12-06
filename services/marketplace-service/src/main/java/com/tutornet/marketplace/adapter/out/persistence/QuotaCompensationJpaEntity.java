package com.tutornet.marketplace.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "marketplace_quota_compensations")
public class QuotaCompensationJpaEntity {
    private static final long LEASE_SECONDS = 300;

    public enum Status {
        PENDING,
        COMPLETED
    }

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private UUID requestId;

    @Column(nullable = false)
    private String resourceType;

    @Column(nullable = false)
    private UUID resourceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(nullable = false)
    private int attempts;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column
    private Instant remoteConsumedAt;

    @Column
    private Instant committedAt;

    @Column
    private UUID attemptToken;

    @Column
    private Instant leaseUntil;

    protected QuotaCompensationJpaEntity() {}

    public QuotaCompensationJpaEntity(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.requestId = requestId;
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.status = Status.PENDING;
        this.nextAttemptAt = at;
        this.createdAt = at;
        this.updatedAt = at;
        claim(at);
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getResourceType() {
        return resourceType;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public Status getStatus() {
        return status;
    }

    public boolean leaseActive(Instant at) {
        return leaseUntil != null && leaseUntil.isAfter(at);
    }

    boolean retryDue(Instant at) {
        return !nextAttemptAt.isAfter(at);
    }

    public UUID attemptToken() {
        return attemptToken;
    }

    public void claim(Instant at) {
        if (attemptToken == null || leaseUntil == null || !leaseUntil.isAfter(at)) {
            attemptToken = UUID.randomUUID();
            leaseUntil = at.plusSeconds(LEASE_SECONDS);
            updatedAt = at;
        }
    }

    public boolean owns(UUID token) {
        return attemptToken != null && attemptToken.equals(token);
    }

    public void completed(Instant at) {
        status = Status.COMPLETED;
        updatedAt = at;
    }

    public void markRemoteConsumed(UUID token, Instant at) {
        requireOwner(token);
        remoteConsumedAt = at;
        updatedAt = at;
    }

    public void markCommitted(UUID token, Instant at) {
        requireOwner(token);
        committedAt = at;
        updatedAt = at;
    }

    private void requireOwner(UUID token) {
        if (!owns(token)) throw new IllegalStateException("Quota compensation attempt is no longer current");
    }

    public boolean committed() {
        return committedAt != null;
    }

    public void retry(Instant at) {
        attempts++;
        nextAttemptAt = at.plusSeconds(Math.min(300, attempts * 5L));
        updatedAt = at;
    }
}
