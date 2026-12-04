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
    @Id private UUID id;
    @Column(nullable = false) private UUID subscriptionId;
    @Column private UUID quotaEpochId;
    @Column(nullable = false) private UUID requestId;
    @Column(nullable = false) private Instant consumedAt;
    @Column private Instant compensatedAt;

    protected QuotaConsumptionJpaEntity() {}
    public QuotaConsumptionJpaEntity(UUID subscriptionId, UUID quotaEpochId, UUID requestId, Instant consumedAt) {
        this.id = UUID.randomUUID(); this.subscriptionId = subscriptionId;
        this.quotaEpochId = quotaEpochId; this.requestId = requestId; this.consumedAt = consumedAt;
    }

    public boolean compensated() { return compensatedAt != null; }

    public void markCompensated(Instant at) { this.compensatedAt = at; }
    public UUID getQuotaEpochId() { return quotaEpochId; }
}
