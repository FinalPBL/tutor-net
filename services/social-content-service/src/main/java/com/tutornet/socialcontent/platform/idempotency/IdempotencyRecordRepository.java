package com.tutornet.socialcontent.platform.idempotency;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@ConditionalOnProperty(prefix = "platform.idempotency", name = "enabled", havingValue = "true")
public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecordJpaEntity, UUID> {

    Optional<IdempotencyRecordJpaEntity> findByOperationScopeAndCallerScopeAndKey(
            String operationScope, String callerScope, String key);

    @Modifying
    @Query(value = """
        INSERT INTO platform_idempotency_record
            (id, operation_scope, caller_scope, idempotency_key, request_fingerprint, state, created_at, expires_at)
        VALUES
            (:id, :operationScope, :callerScope, :key, :fingerprint, 'IN_PROGRESS', :createdAt, :expiresAt)
        ON CONFLICT (operation_scope, caller_scope, idempotency_key) DO NOTHING
        """, nativeQuery = true)
    int insertIfNotExists(
            @Param("id") UUID id,
            @Param("operationScope") String operationScope,
            @Param("callerScope") String callerScope,
            @Param("key") String key,
            @Param("fingerprint") String fingerprint,
            @Param("createdAt") Instant createdAt,
            @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query("""
        UPDATE IdempotencyRecordJpaEntity record
        SET record.state = 'COMPLETED',
            record.responseStatus = :responseStatus,
            record.responseContentType = :responseContentType,
            record.responseBody = :responseBody
        WHERE record.operationScope = :operationScope
          AND record.callerScope = :callerScope
          AND record.key = :key
          AND record.requestFingerprint = :fingerprint
          AND record.state = 'IN_PROGRESS'
        """)
    int completeIfInProgress(
            @Param("operationScope") String operationScope,
            @Param("callerScope") String callerScope,
            @Param("key") String key,
            @Param("fingerprint") String fingerprint,
            @Param("responseStatus") int responseStatus,
            @Param("responseContentType") String responseContentType,
            @Param("responseBody") String responseBody);

    @Modifying
    @Query(value = """
        DELETE FROM platform_idempotency_record
        WHERE id IN (
            SELECT id FROM platform_idempotency_record
            WHERE expires_at < :now
            LIMIT :batchSize
        )
        """, nativeQuery = true)
    int deleteExpiredBatch(@Param("now") Instant now, @Param("batchSize") int batchSize);
}
