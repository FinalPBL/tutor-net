package com.tutornet.marketplace.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;

import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

class MarketplaceExceptionHandlerTest {
    @Test
    void unavailableDependencyMapsToHttp503() {
        ApiProblemFactory problems = mock(ApiProblemFactory.class);
        ProblemDetail body = ProblemDetail.forStatus(503);
        org.mockito.Mockito.when(problems.create(
                        eq(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE),
                        eq("dependency-unavailable"),
                        eq("Service Unavailable"),
                        eq("quota unavailable"),
                        eq("DEPENDENCY_UNAVAILABLE"),
                        any(HttpServletRequest.class)))
                .thenReturn(body);

        ResponseEntity<ProblemDetail> response = new MarketplaceExceptionHandler(problems)
                .domain(DomainException.unavailable("quota unavailable"), mock(HttpServletRequest.class));

        assertThat(response.getStatusCode().value()).isEqualTo(503);
    }
}
