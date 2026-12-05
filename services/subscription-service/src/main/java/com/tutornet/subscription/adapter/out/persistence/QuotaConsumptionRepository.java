package com.tutornet.subscription.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuotaConsumptionRepository extends JpaRepository<QuotaConsumptionJpaEntity, UUID> {
    Optional<QuotaConsumptionJpaEntity> findBySubscriptionIdAndRequestId(UUID subscriptionId, UUID requestId);
}
