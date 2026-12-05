package com.tutornet.subscription.domain;

import java.time.Instant;
import java.util.UUID;

public final class Subscription {
    private final UUID id;
    private final UUID userId;
    private final Plan plan;
    private final SubscriptionStatus status;
    private final int quotaLimit;
    private final int consumed;
    private final Instant startedAt;
    private final Instant updatedAt;
    private final UUID quotaEpochId;

    private Subscription(
            UUID id,
            UUID userId,
            Plan plan,
            SubscriptionStatus status,
            int quotaLimit,
            int consumed,
            Instant startedAt,
            Instant updatedAt,
            UUID quotaEpochId) {
        this.id = id;
        this.userId = userId;
        this.plan = plan;
        this.status = status;
        this.quotaLimit = quotaLimit;
        this.consumed = consumed;
        this.startedAt = startedAt;
        this.updatedAt = updatedAt;
        this.quotaEpochId = quotaEpochId;
    }

    public static Subscription start(UUID userId, Plan plan, QuotaPolicy policy, Instant now) {
        if (userId == null || plan == null || policy == null || now == null) {
            throw new IllegalArgumentException("Subscription fields are required");
        }
        return new Subscription(
                UUID.randomUUID(),
                userId,
                plan,
                SubscriptionStatus.ACTIVE,
                policy.limit(plan),
                0,
                now,
                now,
                UUID.randomUUID());
    }

    public static Subscription restore(
            UUID id,
            UUID userId,
            Plan plan,
            SubscriptionStatus status,
            int quotaLimit,
            int consumed,
            Instant startedAt,
            Instant updatedAt) {
        return new Subscription(id, userId, plan, status, quotaLimit, consumed, startedAt, updatedAt, null);
    }

    public static Subscription restore(
            UUID id,
            UUID userId,
            Plan plan,
            SubscriptionStatus status,
            int quotaLimit,
            int consumed,
            Instant startedAt,
            Instant updatedAt,
            UUID quotaEpochId) {
        return new Subscription(id, userId, plan, status, quotaLimit, consumed, startedAt, updatedAt, quotaEpochId);
    }

    public Subscription changePlan(Plan next, QuotaPolicy policy, Instant now) {
        requireActive();
        return copy(next, SubscriptionStatus.ACTIVE, policy.limit(next), 0, now, UUID.randomUUID());
    }

    public Subscription expire(Instant now) {
        requireActive();
        return copy(plan, SubscriptionStatus.EXPIRED, quotaLimit, consumed, now, quotaEpochId);
    }

    public Subscription consume(UUID requestId, Instant now) {
        requireActive();
        if (requestId == null || now == null) throw new IllegalArgumentException("Consumption fields are required");
        if (consumed >= quotaLimit) throw new SubscriptionException("Quota exhausted");
        return copy(plan, status, quotaLimit, consumed + 1, now, quotaEpochId);
    }

    public Subscription refundOne(Instant now) {
        requireActive();
        if (now == null) throw new IllegalArgumentException("Compensation time is required");
        if (consumed <= 0) throw new SubscriptionException("No consumed quota is available for compensation");
        return copy(plan, status, quotaLimit, consumed - 1, now, quotaEpochId);
    }

    private void requireActive() {
        if (status != SubscriptionStatus.ACTIVE) throw new SubscriptionException("Subscription is not active");
    }

    private Subscription copy(
            Plan next, SubscriptionStatus nextStatus, int nextLimit, int nextConsumed, Instant now, UUID epoch) {
        return new Subscription(id, userId, next, nextStatus, nextLimit, nextConsumed, startedAt, now, epoch);
    }

    public UUID id() {
        return id;
    }

    public UUID userId() {
        return userId;
    }

    public Plan plan() {
        return plan;
    }

    public SubscriptionStatus status() {
        return status;
    }

    public int remainingQuota() {
        return quotaLimit - consumed;
    }

    public int quotaLimit() {
        return quotaLimit;
    }

    public int consumed() {
        return consumed;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public UUID quotaEpochId() {
        return quotaEpochId;
    }
}
