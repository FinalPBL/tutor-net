package com.tutornet.marketplace.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.marketplace.application.usecase.MatchingDependencyUnavailableException;
import com.tutornet.marketplace.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.Test;

class MarketplaceExceptionHandlerTest {
    @Test
    void mapsMatchingDependencyOutageTo503() {
        var response = new MarketplaceExceptionHandler(new ApiProblemFactory())
                .matchingDependency(new MatchingDependencyUnavailableException("search"), null);

        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody().getProperties()).containsEntry("code", "DEPENDENCY_UNAVAILABLE");
    }
}
