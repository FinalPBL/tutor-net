package com.tutornet.search.support;

import com.tutornet.search.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

public final class SearchFixtures {
    private SearchFixtures() {}

    public static UUID id(int n) {
        return UUID.fromString("00000000-0000-4000-8000-" + String.format("%012d", n));
    }

    public static final UUID TUTOR = id(1),
            SECOND = id(2),
            OPPORTUNITY = id(3),
            MATH = id(11),
            PHYSICS = id(12),
            GRADE10 = id(21),
            GRADE12 = id(22),
            AREA = id(31);

    public static ProjectionData.Profile profile() {
        return new ProjectionData.Profile(
                true,
                "Tutor sample",
                "Public bio",
                List.of(AREA),
                List.of("ONLINE", "OFFLINE"),
                List.of(
                        new ProjectionData.Rate(new BigDecimal("100000"), "VND", "HOUR"),
                        new ProjectionData.Rate(new BigDecimal("50000"), "VND", "SESSION")));
    }

    public static ProjectionData.Skills skills() {
        return new ProjectionData.Skills(List.of(
                new ProjectionData.Capability(MATH, List.of(GRADE10), List.of()),
                new ProjectionData.Capability(PHYSICS, List.of(GRADE12), List.of())));
    }

    public static ProjectionData.Availability availability() {
        return new ProjectionData.Availability(List.of(
                new ProjectionData.Window(Instant.parse("2030-01-01T09:00:00Z"), Instant.parse("2030-01-01T11:00:00Z")),
                new ProjectionData.Window(
                        Instant.parse("2030-01-02T13:00:00Z"), Instant.parse("2030-01-02T15:00:00Z"))));
    }

    public static ProjectionData.Opportunity opportunity(String status) {
        return new ProjectionData.Opportunity(
                status,
                "Math tutoring",
                MATH,
                GRADE10,
                List.of(AREA),
                List.of("ONLINE"),
                new ProjectionData.Rate(new BigDecimal("120000"), "VND", "HOUR"),
                availability().windows(),
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2099-01-01T00:00:00Z"));
    }

    public static List<ProjectionChange> changes() {
        return List.of(
                new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 1, profile()),
                new ProjectionChange(TUTOR, ProjectionSource.SKILLS, 1, skills()),
                new ProjectionChange(TUTOR, ProjectionSource.AVAILABILITY, 1, availability()),
                new ProjectionChange(
                        TUTOR, ProjectionSource.REPUTATION, 1, new ProjectionData.Reputation(new BigDecimal("4.5"), 2)),
                new ProjectionChange(OPPORTUNITY, ProjectionSource.OPPORTUNITY, 1, opportunity("OPEN")));
    }
}
