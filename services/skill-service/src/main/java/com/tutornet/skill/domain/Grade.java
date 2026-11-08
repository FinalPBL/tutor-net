package com.tutornet.skill.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Grade domain entity representing a grade or level.
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Grade {

    @EqualsAndHashCode.Include
    private final UUID id;

    private final String code;
    private String name;
    private int sortOrder;
    private EntityStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    public Grade(UUID id, String code, String name, EntityStatus status, Instant createdAt, Instant updatedAt) {
        this(id, code, name, 0, status, createdAt, updatedAt);
    }

    public Grade(
            UUID id,
            String code,
            String name,
            int sortOrder,
            EntityStatus status,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null) {
            throw new IllegalArgumentException("Grade ID cannot be null");
        }
        validateCode(code);
        validateName(name);

        this.id = id;
        this.code = code.trim().toUpperCase();
        this.name = name.trim();
        this.sortOrder = sortOrder;
        this.status = status != null ? status : EntityStatus.ACTIVE;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    public static Grade create(UUID id, String code, String name, Instant now) {
        return create(id, code, name, 0, now);
    }

    public static Grade create(UUID id, String code, String name, int sortOrder, Instant now) {
        return new Grade(id, code, name, sortOrder, EntityStatus.ACTIVE, now, now);
    }

    private void validateCode(String code) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Grade code cannot be null or blank");
        }
        if (code.trim().length() < 2 || code.trim().length() > 64) {
            throw new IllegalArgumentException("Grade code must be between 2 and 64 characters");
        }
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Grade name cannot be null or blank");
        }
        if (name.trim().length() > 100) {
            throw new IllegalArgumentException("Grade name cannot exceed 100 characters");
        }
    }

    public void updateDetails(String name, Instant updatedAt) {
        validateName(name);
        this.name = name.trim();
        this.updatedAt = updatedAt;
    }

    public void updateSortOrder(Integer sortOrder, Instant updatedAt) {
        if (sortOrder != null) {
            this.sortOrder = sortOrder;
            this.updatedAt = updatedAt;
        }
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
