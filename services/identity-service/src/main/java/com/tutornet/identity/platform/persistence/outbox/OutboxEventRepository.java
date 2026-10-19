package com.tutornet.identity.platform.persistence.outbox;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public interface OutboxEventRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    @Query(value = """
        SELECT * FROM platform_outbox_event
        WHERE status = 'PENDING'
           OR (status = 'FAILED' AND attempts < max_attempts AND (next_attempt_at IS NULL OR next_attempt_at <= :now))
        ORDER BY created_at ASC
        LIMIT :batchSize
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEventJpaEntity> findClaimableEvents(@Param("now") Instant now, @Param("batchSize") int batchSize);

    @Modifying
    @Query("""
        UPDATE OutboxEventJpaEntity event
        SET event.status = :status,
            event.publishedAt = :publishedAt,
            event.lastError = null,
            event.claimToken = null,
            event.leaseUntil = null
        WHERE event.id = :id
          AND event.status = com.tutornet.identity.platform.persistence.outbox.OutboxStatus.PROCESSING
          AND event.claimToken = :claimToken
        """)
    int markPublishedIfClaimed(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("status") OutboxStatus status,
            @Param("publishedAt") Instant publishedAt);

    @Modifying
    @Query("""
        UPDATE OutboxEventJpaEntity event
        SET event.status = :status,
            event.nextAttemptAt = :nextAttemptAt,
            event.lastError = :lastError,
            event.maxAttempts = :maxAttempts,
            event.claimToken = null,
            event.leaseUntil = null
        WHERE event.id = :id
          AND event.status = com.tutornet.identity.platform.persistence.outbox.OutboxStatus.PROCESSING
          AND event.claimToken = :claimToken
        """)
    int markFailedIfClaimed(
            @Param("id") UUID id,
            @Param("claimToken") UUID claimToken,
            @Param("status") OutboxStatus status,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("lastError") String lastError,
            @Param("maxAttempts") int maxAttempts);

    @Query(value = """
        SELECT * FROM platform_outbox_event
        WHERE status = 'PROCESSING' AND lease_until < :cutoff
        ORDER BY lease_until, id
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<OutboxEventJpaEntity> findAbandonedEvents(@Param("cutoff") Instant cutoff);
}
