package com.tutornet.skill.domain;

import lombok.EqualsAndHashCode;
import lombok.Getter;

import java.time.Instant;
import java.util.*;

/**
 * Aggregate Root representing a Tutor's verified teaching capability and skill set.
 * Boundaries: Owned by Skill Service, references tutorUserId logically.
 */
@Getter
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class TutorCapability {

    @EqualsAndHashCode.Include
    private final UUID tutorUserId;
    private final Set<TeachingPair> teachingPairs;
    private final Set<UUID> skillIds;
    private Instant updatedAt;

    public TutorCapability(UUID tutorUserId, Set<TeachingPair> teachingPairs, Set<UUID> skillIds, Instant updatedAt) {
        if (tutorUserId == null) {
            throw new IllegalArgumentException("Tutor user ID cannot be null");
        }
        this.tutorUserId = tutorUserId;
        this.teachingPairs = new HashSet<>(teachingPairs != null ? teachingPairs : Collections.emptySet());
        this.skillIds = new HashSet<>(skillIds != null ? skillIds : Collections.emptySet());
        this.updatedAt = updatedAt != null ? updatedAt : Instant.now();
    }

    public static TutorCapability createEmpty(UUID tutorUserId, Instant now) {
        return new TutorCapability(tutorUserId, Collections.emptySet(), Collections.emptySet(), now);
    }

    public void updateTeachingPairs(Set<TeachingPair> newPairs, Instant now) {
        if (newPairs == null) {
            throw new IllegalArgumentException("Teaching pairs set cannot be null");
        }
        for (TeachingPair pair : newPairs) {
            if (pair == null) {
                throw new IllegalArgumentException("Teaching pair cannot be null");
            }
        }
        this.teachingPairs.clear();
        this.teachingPairs.addAll(newPairs);
        this.updatedAt = now;
    }

    public void updateSkills(Set<UUID> newSkillIds, Instant now) {
        if (newSkillIds == null) {
            throw new IllegalArgumentException("Skill IDs set cannot be null");
        }
        for (UUID skillId : newSkillIds) {
            if (skillId == null) {
                throw new IllegalArgumentException("Skill ID cannot be null");
            }
        }
        this.skillIds.clear();
        this.skillIds.addAll(newSkillIds);
        this.updatedAt = now;
    }

    public Set<TeachingPair> getTeachingPairs() {
        return Collections.unmodifiableSet(teachingPairs);
    }

    public Set<UUID> getSkillIds() {
        return Collections.unmodifiableSet(skillIds);
    }
}
