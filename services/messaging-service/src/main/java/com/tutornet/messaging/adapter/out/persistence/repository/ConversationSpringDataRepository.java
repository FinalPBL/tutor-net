package com.tutornet.messaging.adapter.out.persistence.repository;

import com.tutornet.messaging.adapter.out.persistence.entity.ConversationJpaEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ConversationSpringDataRepository extends JpaRepository<ConversationJpaEntity, UUID> {

    Optional<ConversationJpaEntity> findByParticipantAAndParticipantB(UUID participantA, UUID participantB);

    @Query("SELECT c FROM ConversationJpaEntity c WHERE c.participantA = :userId OR c.participantB = :userId"
            + " ORDER BY c.createdAt DESC")
    List<ConversationJpaEntity> findByUser(UUID userId);

    @Modifying
    @Query(
            value = "INSERT INTO conversations (id, participant_a_user_id, participant_b_user_id, created_at)"
                    + " VALUES (:id, :a, :b, :createdAt) ON CONFLICT ON CONSTRAINT uq_conversation_pair DO NOTHING",
            nativeQuery = true)
    void insertIfAbsent(UUID id, UUID a, UUID b, Instant createdAt);
}
