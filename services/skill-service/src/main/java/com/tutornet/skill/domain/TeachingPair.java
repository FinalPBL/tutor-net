package com.tutornet.skill.domain;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.util.UUID;

/**
 * Value Object representing a teaching pair of Subject and Grade.
 * Uniquely identifies what subject and grade combination can be taught.
 */
@Getter
@EqualsAndHashCode
@ToString
public final class TeachingPair {

    private final UUID subjectId;
    private final UUID gradeId;

    public TeachingPair(UUID subjectId, UUID gradeId) {
        if (subjectId == null) {
            throw new IllegalArgumentException("Subject ID in TeachingPair cannot be null");
        }
        if (gradeId == null) {
            throw new IllegalArgumentException("Grade ID in TeachingPair cannot be null");
        }
        this.subjectId = subjectId;
        this.gradeId = gradeId;
    }

    public static TeachingPair of(UUID subjectId, UUID gradeId) {
        return new TeachingPair(subjectId, gradeId);
    }
}
