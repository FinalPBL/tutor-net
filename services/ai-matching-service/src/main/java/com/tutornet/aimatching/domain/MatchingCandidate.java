package com.tutornet.aimatching.domain;

import java.util.List;

public record MatchingCandidate(String tutorId, List<TutorCapability> capabilities, List<String> modes) {
    public MatchingCandidate {
        tutorId = tutorId == null ? "" : tutorId;
        capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
        modes = modes == null ? List.of() : List.copyOf(modes);
    }
}
