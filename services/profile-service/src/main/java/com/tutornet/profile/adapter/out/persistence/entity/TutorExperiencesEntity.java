package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "tutor_experiences")
public class TutorExperiencesEntity {
    @Id
    @Column(name = "id", nullable = false)
    public UUID id;

    @Column(name = "tutor_profile_id", nullable = false)
    public UUID tutorProfileId;

    @Column(name = "title", nullable = true, length = 255)
    public String title;

    @Column(name = "organization", nullable = true, length = 255)
    public String organization;

    @Column(name = "description", nullable = true, columnDefinition = "text")
    public String description;

    @Column(name = "start_date", nullable = true)
    public LocalDate startDate;

    @Column(name = "end_date", nullable = true)
    public LocalDate endDate;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
