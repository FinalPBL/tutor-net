package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "learner_profiles")
public class LearnerProfile {
    @Id
    public UUID id;

    @Column(name = "user_profile_id", nullable = false, unique = true)
    public UUID userProfileId;

    @Column(name = "current_grade", length = 50)
    public String currentGrade;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
