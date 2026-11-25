package com.tutornet.skill.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Subject domain entity representing a standardized teaching subject.
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Subject {

    @EqualsAndHashCode.Include
    private final UUID id;

    private final String code;
    private String name;
    private String description;
    private EntityStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    public Subject(
            UUID id,
            String code,
            String name,
            String description,
            EntityStatus status,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null) {
            throw new IllegalArgumentException("Subject ID cannot be null");
        }
        validateCode(code);
        validateName(name);

        this.id = id;
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.description = description;
        this.status = status != null ? status : EntityStatus.ACTIVE;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    public static Subject create(UUID id, String code, String name, String description, Instant now) {
        return new Subject(id, code, name, description, EntityStatus.ACTIVE, now, now);
    }

    private void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Subject code cannot be null or blank");
        }
        if (code.trim().length() < 2 || code.trim().length() > 64) {
            throw new IllegalArgumentException("Subject code must be between 2 and 64 characters");
        }
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Subject name cannot be null or blank");
        }
        if (name.trim().length() < 2 || name.trim().length() > 150) {
            throw new IllegalArgumentException("Subject name must be between 2 and 150 characters");
        }
    }

    public void updateDetails(String name, String description, Instant updatedAt) {
        validateName(name);
        this.name = name.trim();
        this.description = description;
        this.updatedAt = updatedAt;
    }

    public void activate(Instant updatedAt) {
        this.status = EntityStatus.ACTIVE;
        this.updatedAt = updatedAt;
    }

    public void deactivate(Instant updatedAt) {
        this.status = EntityStatus.INACTIVE;
        this.updatedAt = updatedAt;
    }
}
