package com.tutornet.messaging.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "conversations")
public class ConversationJpaEntity {

    @Id
    private UUID id;

    @Column(name = "participant_a_user_id", nullable = false)
    private UUID participantA;

    @Column(name = "participant_b_user_id", nullable = false)
    private UUID participantB;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ConversationJpaEntity() {}

    public UUID getId() {
        return id;
    }

    public UUID getParticipantA() {
        return participantA;
    }

    public UUID getParticipantB() {
        return participantB;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
