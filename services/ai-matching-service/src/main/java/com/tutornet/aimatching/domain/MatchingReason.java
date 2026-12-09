package com.tutornet.aimatching.domain;

import java.util.Objects;

public record MatchingReason(String code, String evidence) {
    public MatchingReason {
        Objects.requireNonNull(code, "code must not be null");
        Objects.requireNonNull(evidence, "evidence must not be null");
    }
}
