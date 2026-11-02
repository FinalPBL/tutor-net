package com.tutornet.socialcontent.platform.persistence.inbox;

import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public interface InboxEventRepository extends JpaRepository<InboxEventJpaEntity, String> {

    @Modifying
    @Query("DELETE FROM InboxEventJpaEntity e WHERE e.processedAt < :cutoff")
    int deleteByProcessedAtBefore(@Param("cutoff") Instant cutoff);
}
