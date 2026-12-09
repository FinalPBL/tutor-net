package com.tutornet.marketplace.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuotaCompensationRepository extends JpaRepository<QuotaCompensationJpaEntity, UUID> {
    Optional<QuotaCompensationJpaEntity> findByUserIdAndRequestIdAndResourceTypeAndResourceId(
            UUID userId, UUID requestId, String resourceType, UUID resourceId);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndStatus(
            UUID userId, QuotaCompensationJpaEntity.Status status);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndRemoteConsumedAtNotNullAndCommittedAtNull(UUID userId);

    List<QuotaCompensationJpaEntity> findTop50ByStatusAndNextAttemptAtBeforeOrderByCreatedAt(
            QuotaCompensationJpaEntity.Status status, Instant at);
}
