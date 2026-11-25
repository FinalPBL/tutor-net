package com.tutornet.skill.adapter.in.web.dto;

import com.tutornet.skill.domain.Skill;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public final class SkillDto {

    private SkillDto() {}

    public record LinkSubjectRequest(UUID skillId, UUID subjectId) {}

    public record CreateSkillRequest(
            @NotBlank(message = "name is required")
            @Size(min = 1, max = 150, message = "name must be between 1 and 150 characters")
            String name,

            String description,

            Set<UUID> subjectIds) {}

    public record UpdateSkillRequest(
            @Size(min = 1, max = 150, message = "name must be between 1 and 150 characters")
            String name,

            String description,

            Set<UUID> subjectIds,

            Boolean active) {}

    public record SkillResponse(
            UUID id,
            String name,
            String description,
            String status,
            Set<UUID> subjectIds,
            Instant createdAt,
            Instant updatedAt) {
        public static SkillResponse from(Skill skill) {
            return new SkillResponse(
                    skill.getId(),
                    skill.getName(),
                    skill.getDescription(),
                    skill.getStatus().name(),
                    skill.getSubjectIds(),
                    skill.getCreatedAt(),
                    skill.getUpdatedAt());
        }
    }
}
