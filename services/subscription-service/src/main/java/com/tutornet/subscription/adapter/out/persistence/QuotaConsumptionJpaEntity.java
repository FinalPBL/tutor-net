package com.tutornet.subscription.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscription_quota_consumptions")
public class QuotaConsumptionJpaEntity {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID subscriptionId;

    @Column
    private UUID quotaEpochId;

    @Column(nullable = false)
    private UUID requestId;

    @Column
    private Instant consumedAt;

    @Column
    private Instant compensatedAt;

    @Column
    private Instant cancelledAt;

    protected QuotaConsumptionJpaEntity() {}

    public QuotaConsumptionJpaEntity(UUID subscriptionId, UUID quotaEpochId, UUID requestId, Instant consumedAt) {
        this.id = UUID.randomUUID();
        this.subscriptionId = subscriptionId;
        this.quotaEpochId = quotaEpochId;
        this.requestId = requestId;
        this.consumedAt = consumedAt;
    }

    public static QuotaConsumptionJpaEntity cancelled(
            UUID subscriptionId, UUID quotaEpochId, UUID requestId, Instant at) {
        var entity = new QuotaConsumptionJpaEntity();
        entity.id = UUID.randomUUID();
        entity.subscriptionId = subscriptionId;
        entity.quotaEpochId = quotaEpochId;
        entity.requestId = requestId;
        entity.cancelledAt = at;
        return entity;
    }

    public boolean compensated() {
        return compensatedAt != null;
    }

    public boolean cancelled() {
        return cancelledAt != null;
    }

    public void markCompensated(Instant at) {
        this.compensatedAt = at;
    }

    public UUID getQuotaEpochId() {
        return quotaEpochId;
    }
}
