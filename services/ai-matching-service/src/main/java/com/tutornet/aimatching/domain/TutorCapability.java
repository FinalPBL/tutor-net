package com.tutornet.aimatching.domain;

import java.util.List;

public record TutorCapability(String subjectId, List<String> gradeIds) {
    public TutorCapability {
        subjectId = subjectId == null ? "" : subjectId;
        gradeIds = gradeIds == null ? List.of() : List.copyOf(gradeIds);
    }
}
