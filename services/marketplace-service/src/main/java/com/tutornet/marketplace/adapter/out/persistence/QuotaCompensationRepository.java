package com.tutornet.marketplace.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface QuotaCompensationRepository extends JpaRepository<QuotaCompensationJpaEntity, UUID> {
    Optional<QuotaCompensationJpaEntity> findByUserIdAndRequestIdAndResourceTypeAndResourceId(
            UUID userId, UUID requestId, String resourceType, UUID resourceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<QuotaCompensationJpaEntity> findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
            UUID userId, UUID requestId, String resourceType, UUID resourceId);

    java.util.List<QuotaCompensationJpaEntity> findByUserIdAndStatus(
            UUID userId, QuotaCompensationJpaEntity.Status status);

    boolean existsByUserIdAndRequestId(UUID userId, UUID requestId);

    long countByUserIdAndRequestId(UUID userId, UUID requestId);

    List<QuotaCompensationJpaEntity> findByUserIdAndStatusAndCommittedAtNull(
            UUID userId, QuotaCompensationJpaEntity.Status status);

    List<QuotaCompensationJpaEntity> findTop50ByStatusAndNextAttemptAtBeforeOrderByCreatedAt(
            QuotaCompensationJpaEntity.Status status, Instant at);
}
