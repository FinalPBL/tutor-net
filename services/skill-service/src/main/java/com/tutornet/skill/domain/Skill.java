package com.tutornet.skill.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Skill domain entity representing a topic, concept, or certification skill.
 * Belongs strictly to one Subject (1-N relationship).
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Skill {

    @EqualsAndHashCode.Include
    private final UUID id;

    private final UUID subjectId;
    private String name;
    private String description;
    private EntityStatus status;
    private final Instant createdAt;
    private Instant updatedAt;

    public Skill(
            UUID id,
            UUID subjectId,
            String name,
            String description,
            EntityStatus status,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null) {
            throw new IllegalArgumentException("Skill ID cannot be null");
        }
        if (subjectId == null) {
            throw new IllegalArgumentException("Subject ID cannot be null");
        }
        validateName(name);

        this.id = id;
        this.subjectId = subjectId;
        this.name = name.trim();
        this.description = description;
        this.status = status != null ? status : EntityStatus.ACTIVE;
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    public static Skill create(UUID id, UUID subjectId, String name, String description, Instant now) {
        return new Skill(id, subjectId, name, description, EntityStatus.ACTIVE, now, now);
    }

    private void validateName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Skill name cannot be null or blank");
        }
        if (name.trim().length() > 150) {
            throw new IllegalArgumentException("Skill name cannot exceed 150 characters");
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
