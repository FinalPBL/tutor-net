package com.tutornet.notification.adapter.out.persistence.repository;

import com.tutornet.notification.adapter.out.persistence.entity.NotificationJpaEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationSpringDataRepository extends JpaRepository<NotificationJpaEntity, UUID> {

    // The unique constraint, not a prior SELECT, decides duplicates, so concurrent redeliveries cannot both insert.
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO notifications (id, recipient_user_id, notification_type, title, body, payload,
                                       source_service, source_event_type, source_event_id, created_at)
            VALUES (:id, :recipient, :type, :title, :body, CAST(:payload AS jsonb),
                    :sourceService, :sourceEventType, :sourceEventId, :createdAt)
            ON CONFLICT ON CONSTRAINT uq_notification_source DO NOTHING
            """)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("recipient") UUID recipient,
            @Param("type") String type,
            @Param("title") String title,
            @Param("body") String body,
            @Param("payload") String payload,
            @Param("sourceService") String sourceService,
            @Param("sourceEventType") String sourceEventType,
            @Param("sourceEventId") UUID sourceEventId,
            @Param("createdAt") Instant createdAt);

    // Source time, followed by event ID, gives replayed events a stable ordering independent of consumer clock.
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE notifications
            SET payload = CASE WHEN
                    (COALESCE(payload ->> 'sentAt', '') COLLATE "C", source_event_id::text COLLATE "C")
                    < (CAST(:sentAt AS text) COLLATE "C", CAST(:sourceEventId AS text) COLLATE "C")
                    THEN CAST(:payload AS jsonb) ELSE payload END,
                source_event_id = CASE WHEN
                    (COALESCE(payload ->> 'sentAt', '') COLLATE "C", source_event_id::text COLLATE "C")
                    < (CAST(:sentAt AS text) COLLATE "C", CAST(:sourceEventId AS text) COLLATE "C")
                    THEN :sourceEventId ELSE source_event_id END,
                created_at = CASE WHEN
                    (COALESCE(payload ->> 'sentAt', '') COLLATE "C", source_event_id::text COLLATE "C")
                    < (CAST(:sentAt AS text) COLLATE "C", CAST(:sourceEventId AS text) COLLATE "C")
                    THEN :createdAt ELSE created_at END
            WHERE recipient_user_id = :recipient AND notification_type = 'NEW_MESSAGE' AND read_at IS NULL
              AND payload ->> 'conversationId' = :conversationId
            """)
    int refreshUnreadChat(
            @Param("recipient") UUID recipient,
            @Param("conversationId") String conversationId,
            @Param("payload") String payload,
            @Param("sourceEventId") UUID sourceEventId,
            @Param("sentAt") String sentAt,
            @Param("createdAt") Instant createdAt);

    List<NotificationJpaEntity> findByRecipientUserIdOrderByCreatedAtDescIdDesc(UUID recipient, Pageable page);

    long countByRecipientUserIdAndReadAtIsNull(UUID recipient);

    boolean existsByIdAndRecipientUserId(UUID id, UUID recipient);

    @Modifying
    @Query("""
            update NotificationJpaEntity n set n.readAt = :now
            where n.id = :id and n.recipientUserId = :recipient and n.readAt is null
            """)
    int markRead(@Param("recipient") UUID recipient, @Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("""
            update NotificationJpaEntity n set n.readAt = :now
            where n.recipientUserId = :recipient and n.readAt is null
            """)
    int markAllRead(@Param("recipient") UUID recipient, @Param("now") Instant now);
}
