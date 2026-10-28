package com.tutornet.search.domain;

import java.util.List;

public enum ProjectionSource {
    PROFILE("profile", "profile-service"),
    SKILLS("skills", "skill-service"),
    AVAILABILITY("availability", "scheduling-service"),
    REPUTATION("reputation", "review-service"),
    OPPORTUNITY("opportunity", "marketplace-service");

    private final String field;
    private final String producer;

    ProjectionSource(String field, String producer) {
        this.field = field;
        this.producer = producer;
    }

    public String field() {
        return field;
    }

    public String producer() {
        return producer;
    }

    public String eventType() {
        return "search." + field + ".snapshot";
    }

    public String topic() {
        return "search." + field + ".v1";
    }

    public IndexType indexType() {
        return this == OPPORTUNITY ? IndexType.OPPORTUNITIES : IndexType.TUTORS;
    }

    public static List<ProjectionSource> forIndex(IndexType type) {
        return type == IndexType.TUTORS ? List.of(PROFILE, SKILLS, AVAILABILITY, REPUTATION) : List.of(OPPORTUNITY);
    }
}
