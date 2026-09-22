package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_profiles")
public class UserProfile {
    @Id
    public UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    public UUID userId;

    @Column(name = "full_name", length = 150, nullable = false)
    public String fullName;

    @Column(columnDefinition = "text")
    public String bio;

    @Column(name = "location_id")
    public UUID locationId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @Column(name = "avatar_object_key", length = 512)
    public String avatarObjectKey;

    public UserProfile() {}
}
