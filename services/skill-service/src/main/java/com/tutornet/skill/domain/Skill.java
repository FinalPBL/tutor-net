package com.tutornet.skill.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * Skill domain entity representing an independent competency, specialty, or certification.
 * Can optionally be linked to 0, 1, or multiple Subjects (N-N).
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class Skill {

    @EqualsAndHashCode.Include
    private final UUID id;

    private String name;
    private String description;
    private EntityStatus status;
    private final Set<UUID> subjectIds;
    private final Instant createdAt;
    private Instant updatedAt;

    public Skill(
            UUID id,
            String name,
            String description,
            EntityStatus status,
            Set<UUID> subjectIds,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null) {
            throw new IllegalArgumentException("Skill ID cannot be null");
        }
        validateName(name);

        this.id = id;
        this.name = name.trim();
        this.description = description;
        this.status = status != null ? status : EntityStatus.ACTIVE;
        this.subjectIds = new HashSet<>(subjectIds != null ? subjectIds : Collections.emptySet());
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    public static Skill create(UUID id, String name, String description, Set<UUID> subjectIds, Instant now) {
        return new Skill(id, name, description, EntityStatus.ACTIVE, subjectIds, now, now);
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

    public void updateSubjectIds(Set<UUID> newSubjectIds, Instant updatedAt) {
        this.subjectIds.clear();
        if (newSubjectIds != null) {
            this.subjectIds.addAll(newSubjectIds);
        }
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

    public Set<UUID> getSubjectIds() {
        return Collections.unmodifiableSet(subjectIds);
    }
}
