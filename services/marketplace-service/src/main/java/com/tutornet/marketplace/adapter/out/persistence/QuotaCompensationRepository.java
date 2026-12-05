package com.tutornet.marketplace.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface QuotaCompensationRepository extends JpaRepository<QuotaCompensationJpaEntity, UUID> {
    Optional<QuotaCompensationJpaEntity> findByUserIdAndRequestIdAndResourceTypeAndResourceId(
            UUID userId, UUID requestId, String resourceType, UUID resourceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<QuotaCompensationJpaEntity> findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
            UUID userId, UUID requestId, String resourceType, UUID resourceId);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndStatus(UUID userId, QuotaCompensationJpaEntity.Status status);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndRemoteConsumedAtNotNullAndCommittedAtNull(UUID userId);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndCommittedAtNull(UUID userId);

    List<QuotaCompensationJpaEntity> findTop50ByStatusAndNextAttemptAtBeforeOrderByCreatedAt(
            QuotaCompensationJpaEntity.Status status, Instant at);
}
