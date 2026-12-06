package com.tutornet.marketplace.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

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

    @Query("""
            select candidate from QuotaCompensationJpaEntity candidate
            where candidate.userId = :userId and candidate.status = :status and candidate.committedAt is null
                and candidate.nextAttemptAt <= :at and (candidate.leaseUntil is null or candidate.leaseUntil <= :at)
                and (candidate.attemptToken is not null or not exists (
                    select otherIntent.id from QuotaCompensationJpaEntity otherIntent
                    where otherIntent.userId = candidate.userId and otherIntent.requestId = candidate.requestId
                        and otherIntent.id <> candidate.id))
            order by candidate.nextAttemptAt, candidate.createdAt, candidate.id
            """)
    List<QuotaCompensationJpaEntity> findRecoveryCandidates(
            UUID userId, QuotaCompensationJpaEntity.Status status, Instant at, Pageable page);

    List<QuotaCompensationJpaEntity> findTop50ByStatusAndNextAttemptAtBeforeOrderByCreatedAt(
            QuotaCompensationJpaEntity.Status status, Instant at);
}
