package com.tutornet.skill.adapter.in.web.dto;

import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class TutorCapabilityDto {

    private TutorCapabilityDto() {}

    public record TeachingPairDto(
            @NotNull(message = "subjectId is required") UUID subjectId,

            @NotNull(message = "gradeId is required") UUID gradeId) {
        public TeachingPair toDomain() {
            return TeachingPair.of(subjectId, gradeId);
        }

        public static TeachingPairDto from(TeachingPair pair) {
            return new TeachingPairDto(pair.getSubjectId(), pair.getGradeId());
        }
    }

    public record DeclareTeachingPairsRequest(
            @NotNull(message = "teachingPairs is required") Set<@Valid TeachingPairDto> teachingPairs) {}

    public record DeclareSkillsRequest(
            @NotNull(message = "skillIds is required") Set<UUID> skillIds) {}

    public record TutorCapabilityResponse(
            UUID tutorUserId, Set<TeachingPairDto> teachingPairs, Set<UUID> skillIds, Instant updatedAt) {
        public static TutorCapabilityResponse from(TutorCapability capability) {
            Set<TeachingPairDto> pairs = capability.getTeachingPairs().stream()
                    .map(TeachingPairDto::from)
                    .collect(Collectors.toSet());

            return new TutorCapabilityResponse(
                    capability.getTutorUserId(), pairs, capability.getSkillIds(), capability.getUpdatedAt());
        }
    }
}
