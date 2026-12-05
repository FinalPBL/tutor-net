package com.tutornet.marketplace.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class MatchingServiceAvailabilityTest {
    @Test
    void disclosesUnavailableScheduleEvaluationWhenPreferencesExist() throws Exception {
        var opportunity = new ObjectMapper().readTree("{\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\"}]}");

        assertThat(MatchingService.unavailableReasons(opportunity))
                .containsExactly("AVAILABILITY_EVALUATION_UNAVAILABLE");
    }
}
