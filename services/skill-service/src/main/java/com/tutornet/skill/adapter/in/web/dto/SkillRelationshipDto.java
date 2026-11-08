package com.tutornet.skill.adapter.in.web.dto;

import com.tutornet.skill.domain.SkillRelationship;
import com.tutornet.skill.domain.SkillRelationshipType;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public final class SkillRelationshipDto {
    private SkillRelationshipDto() {}

    public record CreateRequest(
            @NotNull UUID sourceSkillId,
            @NotNull UUID targetSkillId,
            @NotNull SkillRelationshipType relationshipType) {}

    public record Response(
            UUID id,
            UUID sourceSkillId,
            UUID targetSkillId,
            SkillRelationshipType relationshipType,
            Instant createdAt) {
        public static Response from(SkillRelationship relationship) {
            return new Response(
                    relationship.getId(),
                    relationship.getSourceSkillId(),
                    relationship.getTargetSkillId(),
                    relationship.getRelationshipType(),
                    relationship.getCreatedAt());
        }
    }
}
