package com.tutornet.aimatching.domain;

import java.util.Objects;
import java.util.Optional;

public record MatchingCriteria(String subjectId, String gradeId, DeliveryMode deliveryMode) {
    public MatchingCriteria {
        Objects.requireNonNull(subjectId, "subjectId must not be null");
        Objects.requireNonNull(gradeId, "gradeId must not be null");
        Objects.requireNonNull(deliveryMode, "deliveryMode must not be null");
        if (subjectId.isBlank()) {
            throw new IllegalArgumentException("subjectId must not be blank");
        }
        if (gradeId.isBlank()) {
            throw new IllegalArgumentException("gradeId must not be blank");
        }
    }

    public static Optional<MatchingCriteria> tryParse(String subjectId, String gradeId, String teachingMode) {
        if (subjectId == null || subjectId.isBlank() || gradeId == null || gradeId.isBlank()) {
            return Optional.empty();
        }
        return DeliveryMode.tryParse(teachingMode).map(mode -> new MatchingCriteria(subjectId, gradeId, mode));
    }
}
