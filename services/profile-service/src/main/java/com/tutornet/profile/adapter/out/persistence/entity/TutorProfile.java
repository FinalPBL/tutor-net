package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tutor_profiles")
public class TutorProfile {
    @Id
    public UUID id;

    @Column(name = "user_profile_id", nullable = false, unique = true)
    public UUID userProfileId;

    @Column(name = "experience_years")
    public Integer experienceYears;

    @Column(name = "teaching_mode", length = 32, nullable = false)
    public String teachingMode;

    @Column(name = "verification_status", length = 32, nullable = false)
    public String verificationStatus;

    @Column(name = "explicit_application", nullable = false)
    public boolean explicitApplication;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
