package com.tutornet.marketplace.adapter.out.persistence.entity;

import com.tutornet.marketplace.domain.TutorOffer.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tutor_offers")
public class OfferJpaEntity {

    @Id
    public UUID id;

    @Column(name = "opportunity_id", nullable = false, updatable = false)
    public UUID opportunityId;

    @Column(name = "tutor_user_id", nullable = false, updatable = false)
    public UUID tutorUserId;

    @Column(columnDefinition = "text")
    public String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Status status;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    protected OfferJpaEntity() {}

    public OfferJpaEntity(UUID id) {
        this.id = id;
    }
}
