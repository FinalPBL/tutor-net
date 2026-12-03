package com.tutornet.subscription.adapter.out.persistence;

import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.Subscription;
import com.tutornet.subscription.domain.SubscriptionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscription_accounts")
public class SubscriptionJpaEntity {
    @Id private UUID id;
    @Column(nullable = false, unique = true) private UUID userId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Plan plan;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private SubscriptionStatus status;
    @Column(nullable = false) private int quotaLimit;
    @Column(nullable = false) private int quotaConsumed;
    @Column(nullable = false) private Instant startedAt;
    private Instant expiresAt;
    @Column(nullable = false) private Instant updatedAt;

    protected SubscriptionJpaEntity() {}

    private SubscriptionJpaEntity(Subscription s) {
        id = s.id(); userId = s.userId(); plan = s.plan(); status = s.status();
        quotaLimit = s.quotaLimit(); quotaConsumed = s.consumed();
        startedAt = s.startedAt(); updatedAt = s.updatedAt();
    }

    public static SubscriptionJpaEntity from(Subscription s) { return new SubscriptionJpaEntity(s); }

    public Subscription toDomain() {
        return Subscription.restore(id, userId, plan, status, quotaLimit, quotaConsumed, startedAt, updatedAt);
    }

    public void consumeOne() {
        if (status.name().equals("ACTIVE") && quotaConsumed < quotaLimit) quotaConsumed++;
        else throw new IllegalStateException("Quota exhausted or subscription inactive");
    }

    public UUID getId() { return id; }
}
