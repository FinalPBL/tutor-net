package com.tutornet.notification.platform.persistence.inbox;

import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;

@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public interface InboxEventRepository extends JpaRepository<InboxEventJpaEntity, String> {

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO platform_inbox_event (id, consumer, event_id, processed_at)
            VALUES (:id, :consumer, :eventId, :processedAt)
            ON CONFLICT (consumer, event_id) DO NOTHING
            """)
    int insertIfAbsent(
            @Param("id") String id,
            @Param("consumer") String consumer,
            @Param("eventId") String eventId,
            @Param("processedAt") Instant processedAt);

    @Modifying
    @Query("DELETE FROM InboxEventJpaEntity e WHERE e.processedAt < :cutoff")
    int deleteByProcessedAtBefore(@Param("cutoff") Instant cutoff);
}
