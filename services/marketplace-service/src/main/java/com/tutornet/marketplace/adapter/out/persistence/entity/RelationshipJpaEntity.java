package com.tutornet.marketplace.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "learning_relationships")
public class RelationshipJpaEntity {

    @Id
    public UUID id;

    @Column(name = "opportunity_id", nullable = false)
    public UUID opportunityId;

    @Column(name = "learner_user_id", nullable = false)
    public UUID learnerUserId;

    @Column(name = "tutor_user_id", nullable = false)
    public UUID tutorUserId;

    @Column(name = "accepted_offer_id", nullable = false, unique = true)
    public UUID acceptedOfferId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    protected RelationshipJpaEntity() {}

    public RelationshipJpaEntity(
            UUID id, UUID opportunityId, UUID learnerUserId, UUID tutorUserId, UUID acceptedOfferId, Instant at) {
        this.id = id;
        this.opportunityId = opportunityId;
        this.learnerUserId = learnerUserId;
        this.tutorUserId = tutorUserId;
        this.acceptedOfferId = acceptedOfferId;
        this.createdAt = at;
    }
}
