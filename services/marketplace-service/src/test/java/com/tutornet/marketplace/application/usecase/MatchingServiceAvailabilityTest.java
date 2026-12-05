package com.tutornet.marketplace.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class MatchingServiceAvailabilityTest {
    @Test
    void disclosesUnavailableScheduleEvaluationWhenPreferencesExist() throws Exception {
        var opportunity = new ObjectMapper().readTree("{\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\"}]}");

        assertThat(MatchingService.unavailableReasons(opportunity))
                .containsExactly("AVAILABILITY_EVALUATION_UNAVAILABLE");
    }

    @Test
    void allowsRecommendationToAppendAdditionalUnavailableReasons() throws Exception {
        var opportunity = new ObjectMapper().readTree("{\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\"}]}");

        assertThatCode(() -> MatchingService.unavailableReasons(opportunity).add("FEE_CURRENCY_UNAVAILABLE"))
                .doesNotThrowAnyException();
    }
}
