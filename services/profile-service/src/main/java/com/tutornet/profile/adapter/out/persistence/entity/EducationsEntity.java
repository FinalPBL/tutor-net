package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "educations")
public class EducationsEntity {
    @Id
    @Column(name = "id", nullable = false)
    public UUID id;

    @Column(name = "user_profile_id", nullable = false)
    public UUID userProfileId;

    @Column(name = "institution_name", nullable = false, length = 255)
    public String institutionName;

    @Column(name = "degree", nullable = true, length = 150)
    public String degree;

    @Column(name = "field_of_study", nullable = true, length = 255)
    public String fieldOfStudy;

    @Column(name = "start_year", nullable = true)
    public Integer startYear;

    @Column(name = "end_year", nullable = true)
    public Integer endYear;

    @Column(name = "description", nullable = true, columnDefinition = "text")
    public String description;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
