package com.tutornet.aimatching.domain;

import java.util.List;
import java.util.Objects;

public record EligibleMatch(String tutorId, String decision, List<MatchingReason> reasons, List<String> rankKey) {
    public EligibleMatch {
        Objects.requireNonNull(tutorId, "tutorId must not be null");
        Objects.requireNonNull(decision, "decision must not be null");
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
        rankKey = rankKey == null ? List.of() : List.copyOf(rankKey);
    }
}
