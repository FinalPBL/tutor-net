package com.tutornet.skill.domain;

import java.time.Instant;
import java.util.UUID;
import lombok.Getter;

@Getter
public class SkillRelationship {
    private final UUID id;
    private final UUID sourceSkillId;
    private final UUID targetSkillId;
    private final SkillRelationshipType relationshipType;
    private final Instant createdAt;

    public SkillRelationship(
            UUID id,
            UUID sourceSkillId,
            UUID targetSkillId,
            SkillRelationshipType relationshipType,
            Instant createdAt) {
        if (id == null || sourceSkillId == null || targetSkillId == null || relationshipType == null) {
            throw new IllegalArgumentException("Skill relationship fields cannot be null");
        }
        if (sourceSkillId.equals(targetSkillId)) {
            throw new IllegalArgumentException("A skill cannot relate to itself");
        }
        this.id = id;
        this.sourceSkillId = sourceSkillId;
        this.targetSkillId = targetSkillId;
        this.relationshipType = relationshipType;
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
    }

    public static SkillRelationship create(
            UUID sourceSkillId, UUID targetSkillId, SkillRelationshipType relationshipType, Instant now) {
        return new SkillRelationship(UUID.randomUUID(), sourceSkillId, targetSkillId, relationshipType, now);
    }
}
