package com.tutornet.aimatching.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class MatchingServiceTest {
    private static final UUID OPPORTUNITY = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String MARKETPLACE = "http://marketplace.test";
    private static final String SEARCH = "http://search.test";

    private MockRestServiceServer server;
    private MatchingService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new MatchingService(
                builder.build(), new com.tutornet.aimatching.infrastructure.MatchingProperties(MARKETPLACE, SEARCH));
        Jwt jwt = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .claim("sub", "00000000-0000-0000-0000-000000000002")
                .build();
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_LEARNER"))));
    }

    @AfterEach
    void tearDown() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void keepsOnlyExactHardEligibilityAndRanksByTutorId() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"status\":\"OPEN\",\"subjectId\":\"math\",\"gradeId\":\"1\",\"teachingMode\":\"ONLINE\",\"timePreferences\":{\"timezone\":\"UTC\"},\"feeAmount\":100}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors?")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"items\":["
                                + "{\"id\":\"b\",\"skills\":{\"capabilities\":[{\"subjectId\":\"math\",\"gradeIds\":[\"1\"]}]},\"profile\":{\"modes\":[\"ONLINE\"]}},"
                                + "{\"id\":\"a\",\"skills\":{\"capabilities\":[{\"subjectId\":\"math\",\"gradeIds\":[\"10\"]}]},\"profile\":{\"modes\":[\"ONLINE\"]}},"
                                + "{\"id\":\"c\",\"skills\":{\"capabilities\":[{\"subjectId\":\"math\",\"gradeIds\":[\"1\"]}]},\"profile\":{\"modes\":[\"OFFLINE\"]}}]}",
                        MediaType.APPLICATION_JSON));

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(result.get("items"))
                .isEqualTo(List.of(Map.of(
                        "tutorId",
                        "b",
                        "decision",
                        "ELIGIBLE",
                        "reasons",
                        List.of(
                                Map.of("code", "PUBLIC_PROFILE", "evidence", "Search returned a visible tutor profile"),
                                Map.of(
                                        "code",
                                        "SUBJECT_GRADE",
                                        "evidence",
                                        "Search capability matches subjectId and gradeId"),
                                Map.of(
                                        "code",
                                        "DELIVERY_MODE",
                                        "evidence",
                                        "Search profile mode matches the opportunity")),
                        "rankKey",
                        List.of("subject-grade", "delivery-mode", "b"))));
        assertThat(result.get("unavailableReasons")).isEqualTo(List.of("FEE_CURRENCY_UNAVAILABLE"));
        server.verify();
    }

    @Test
    void reportsMarketplaceUnavailableAsDependencyFailure() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withServerError());

        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("marketplace dependency is unavailable");
        server.verify();
    }

    @Test
    void doesNotMatchWhenOpportunityEligibilityFieldsAreMissing() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess("{\"status\":\"OPEN\",\"timePreferences\":{}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors?")))
                .andRespond(withSuccess(
                        "{\"items\":[{\"id\":\"a\",\"skills\":{\"capabilities\":[{\"subjectId\":\"\",\"gradeIds\":[\"\"]}]},\"profile\":{\"modes\":[]}}]}",
                        MediaType.APPLICATION_JSON));

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(result.get("items")).isEqualTo(List.of());
        assertThat(result.get("unavailableReasons")).isEqualTo(List.of("AVAILABILITY_TIMEZONE_UNAVAILABLE"));
        server.verify();
    }
}
