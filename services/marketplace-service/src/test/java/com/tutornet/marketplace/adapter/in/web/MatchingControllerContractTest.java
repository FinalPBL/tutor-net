package com.tutornet.marketplace.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchingControllerContractTest {
    @Test
    void defaultsRecommendationLimitToTwenty() {
        var request = new MatchingController.RecommendationRequest(UUID.randomUUID(), null);

        assertThat(request.limit()).isEqualTo(20);
    }
}
