package com.tutornet.aimatching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.sun.net.httpserver.HttpServer;
import com.tutornet.aimatching.adapter.in.web.AssistantController;
import com.tutornet.aimatching.adapter.out.http.HttpAssistantInputs;
import com.tutornet.aimatching.adapter.out.http.SocialGraphFollowingAdapter;
import com.tutornet.aimatching.adapter.out.parser.DisabledQuestionConstraintParser;
import com.tutornet.aimatching.adapter.out.parser.LocalQwenQuestionConstraintParser;
import com.tutornet.aimatching.application.port.in.AssistantOutcome;
import com.tutornet.aimatching.application.port.in.AssistantTutorResult;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.application.usecase.AssistantTutorRecommendationUseCase;
import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import com.tutornet.aimatching.platform.configuration.SecurityProperties;
import com.tutornet.aimatching.platform.web.error.ApiProblemFactory;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class AssistantAuthenticatedSnapshotTest {
    private static final UUID OPPORTUNITY = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String MARKETPLACE = "http://marketplace.test";
    private static final String SEARCH = "http://search.test";
    private static final String AUDIENCE = "tutornet-api";
    private static final String LEARNER = "00000000-0000-0000-0000-000000000002";
    private static final String SUBJECT_ID = "00000000-0000-4000-8000-000000000010";
    private static final String GRADE_ID = "00000000-0000-4000-8000-000000000011";
    private static final String TUTOR_A = "10000000-0000-0000-0000-000000000001";

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void identityLearnerScopeGatesOwnedOpportunityAndRelaysSameBearerToSnapshot() {
        var properties = new AssistantProperties(AUDIENCE, false, false);
        assertScopedSnapshot(
                properties,
                new DisabledQuestionConstraintParser(properties),
                "\"useSelectedCriteriaOnly\":true",
                "ONLINE",
                "ONLINE");
    }

    @Test
    void groundedQuestionNarrowsOwnedOpportunityBeforeAuthenticatedSnapshot() throws IOException {
        var parserRequest = new AtomicReference<String>();
        var parserAuthorization = new AtomicReference<String>();
        var parserServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        parserServer.createContext("/parse", exchange -> {
            try (exchange) {
                parserRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                parserAuthorization.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
                byte[] response =
                        "{\"deliveryMode\":\"OFFLINE\",\"opportunityMode\":\"BOTH\"}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        parserServer.start();
        try {
            var properties = new AssistantProperties(
                    AUDIENCE, true, false, parserServer.getAddress().getPort());
            assertScopedSnapshot(
                    properties,
                    new LocalQwenQuestionConstraintParser(properties),
                    "\"question\":\"prefer offline\"",
                    "BOTH",
                    "OFFLINE");
            var json = JsonMapper.builder().build();
            assertThat(json.readTree(parserRequest.get()))
                    .isEqualTo(json.readTree("{\"question\":\"prefer offline\",\"opportunityMode\":\"BOTH\"}"));
            assertThat(parserAuthorization.get()).isNull();
        } finally {
            parserServer.stop(0);
        }
    }

    private void assertScopedSnapshot(
            AssistantProperties assistantProperties,
            QuestionConstraintParser parser,
            String questionFields,
            String opportunityMode,
            String snapshotMode) {
        String issuer = "https://identity.example.test";
        Instant now = Instant.parse("2026-12-15T00:00:00Z");
        var matchingProperties = new MatchingProperties(MARKETPLACE, SEARCH, false, "");
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = builder.build();
        var inputs = new HttpAssistantInputs(
                client,
                matchingProperties,
                assistantProperties,
                new SocialGraphFollowingAdapter(client, matchingProperties));
        var useCase = new AssistantTutorRecommendationUseCase(inputs, parser);
        var controller = new AssistantController(
                useCase,
                assistantProperties,
                new SecurityProperties(SecurityProperties.Mode.JWT, false, List.of(), issuer, false),
                Clock.fixed(now, ZoneOffset.UTC),
                new ApiProblemFactory());
        var claims = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .header("typ", "at+jwt")
                .issuer(issuer)
                .subject(LEARNER)
                .audience(List.of(AUDIENCE))
                .expiresAt(now.plusSeconds(60))
                .claim("roles", List.of("LEARNER"));
        var oldToken = new JwtAuthenticationToken(claims.build(), List.of(new SimpleGrantedAuthority("ROLE_LEARNER")));
        SecurityContextHolder.getContext().setAuthentication(oldToken);
        assertThat(controller
                        .recommend(ownedQuestionRequest(questionFields), oldToken)
                        .getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        server.verify();

        var scopedToken = new JwtAuthenticationToken(
                claims.claim("scope", "ai.assistant.recommend").build(),
                List.of(new SimpleGrantedAuthority("ROLE_LEARNER")));
        SecurityContextHolder.getContext().setAuthentication(scopedToken);
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(opportunityJson(opportunityMode), MediaType.APPLICATION_JSON));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=" + snapshotMode))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(searchSnapshotJson(snapshotMode), MediaType.APPLICATION_JSON));

        var response = controller.recommend(ownedQuestionRequest(questionFields), scopedToken);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(response.getBody()).isInstanceOfSatisfying(AssistantTutorResult.class, result -> {
            assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
            assertThat(result.complete()).isTrue();
            assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_A);
        });
        server.verify();
    }

    private static MockHttpServletRequest ownedQuestionRequest(String questionFields) {
        var request = new MockHttpServletRequest("POST", "/api/v1/ai/assistant/tutor-recommendations");
        String body =
                "{\"mode\":\"QUESTION\",\"selectedOpportunityId\":\"" + OPPORTUNITY + "\"," + questionFields + "}";
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private static String opportunityJson(String mode) {
        return "{\"id\":\"" + OPPORTUNITY + "\",\"learnerUserId\":\"" + LEARNER
                + "\",\"status\":\"OPEN\",\"subjectId\":\"" + SUBJECT_ID + "\",\"gradeId\":\"" + GRADE_ID
                + "\",\"teachingMode\":\"" + mode + "\",\"updatedAt\":\"2026-01-01T00:00:00Z\"}";
    }

    private static String searchSnapshotJson(String mode) {
        return "{\"items\":[{\"id\":\"" + TUTOR_A + "\",\"skills\":{\"capabilities\":[{\"subjectId\":\"" + SUBJECT_ID
                + "\",\"gradeIds\":[\"" + GRADE_ID + "\"],\"skillIds\":[]}]},"
                + "\"profile\":{\"fullName\":\"Tutor\",\"areaIds\":[],\"modes\":[\"" + mode + "\"],"
                + "\"rates\":[{\"amount\":10.00,\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}]}}],"
                + "\"total\":1,\"nextCursor\":null}";
    }
}
