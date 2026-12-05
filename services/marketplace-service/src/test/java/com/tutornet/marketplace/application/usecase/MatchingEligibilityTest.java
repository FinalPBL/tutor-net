package com.tutornet.marketplace.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MatchingEligibilityTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void acceptsOnlyACompleteAuthoritativeEligibleTutorRecord() throws Exception {
        var opportunity = json.readTree("""
                {"subjectId":"s","gradeId":"g","teachingMode":"ONLINE",
                 "timePreferences":[{"dayOfWeek":"MONDAY"}],"location":{"province":"P"}}
                """);
        var candidate = json.readTree("""
                {"id":"t","activeAccount":true,"eligibleTutor":true,
                 "profile":{"visible":true,"modes":["ONLINE"],"rates":[{"amount":1}],
                            "location":{"province":"P"}},
                 "skills":{"capabilities":[{"subjectId":"s","gradeIds":["g"]}]},
                 "availability":{"windows":[{"dayOfWeek":"MONDAY"}]}}
                """);

        assertThat(MatchingService.eligible(candidate, opportunity)).isTrue();
    }

    @Test
    void rejectsInactiveOrIneligibleTutorEvenWhenFactsAreExplicit() throws Exception {
        var opportunity = json.readTree("{\"subjectId\":\"s\",\"gradeId\":\"g\",\"teachingMode\":\"ONLINE\"}");
        var candidate = json.readTree("""
                {"id":"t","activeAccount":false,"eligibleTutor":true,"profile":{"visible":true,"modes":["ONLINE"]},
                 "skills":{"capabilities":[{"subjectId":"s","gradeIds":["g"]}]}}
                """);

        assertThat(MatchingService.eligible(candidate, opportunity)).isFalse();
    }

    @Test
    void failsClosedForUnknownMandatoryAccountVisibilityAvailabilityRateOrLocation() throws Exception {
        var opportunity = json.readTree("""
                {"subjectId":"s","gradeId":"g","teachingMode":"ONLINE",
                 "timePreferences":[{"dayOfWeek":"MONDAY"}],"feeAmount":1,"location":{"province":"P"}}
                """);
        var candidate = json.readTree("""
                {"id":"t","profile":{"visible":true,"modes":["ONLINE"]},
                 "skills":{"capabilities":[{"subjectId":"s","gradeIds":["g"]}]}}
                """);

        assertThat(MatchingService.eligible(candidate, opportunity)).isFalse();
    }

    @Test
    void rejectsKnownButMismatchedAvailability() throws Exception {
        var opportunity = json.readTree("{\"subjectId\":\"s\",\"gradeId\":\"g\",\"teachingMode\":\"ONLINE\",\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\"}]}");
        var candidate = json.readTree("""
                {"id":"t","activeAccount":true,"eligibleTutor":true,"profile":{"visible":true,"modes":["ONLINE"]},
                 "skills":{"capabilities":[{"subjectId":"s","gradeIds":["g"]}]},"availability":{"windows":[{"dayOfWeek":"TUESDAY"}]}}
                """);

        assertThat(MatchingService.eligible(candidate, opportunity)).isFalse();
    }

    @Test
    void ordersEligibleResultsByStableTutorIdOnly() {
        var matches = new ArrayList<Map<String, Object>>();
        matches.add(new LinkedHashMap<>(Map.of("tutorId", "b")));
        matches.add(new LinkedHashMap<>(Map.of("tutorId", "a")));

        MatchingService.sortMatches(matches);

        assertThat(matches).extracting(item -> item.get("tutorId")).containsExactly("a", "b");
    }
}
