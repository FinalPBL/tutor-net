package com.tutornet.aimatching.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.aimatching.application.port.in.AssistantMode;
import com.tutornet.aimatching.application.port.in.AssistantTutorRecommendations;
import com.tutornet.aimatching.application.port.in.AssistantTutorResult;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import com.tutornet.aimatching.platform.configuration.SecurityProperties;
import com.tutornet.aimatching.platform.web.error.ApiProblemFactory;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class AssistantControllerTest {
    private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");
    private static final String ISSUER = "https://identity.example.test";
    private static final String ACTOR = "00000000-0000-4000-8000-000000000001";
    private static final String QUESTION = """
            {"mode":"QUESTION","selectedOpportunityId":"00000000-0000-4000-8000-000000000002",
             "question":"prefer online"}""";
    private final AssistantTutorRecommendations service = mock(AssistantTutorRecommendations.class);
    private final AssistantController controller = new AssistantController(
            service,
            new AssistantProperties("tutornet-api"),
            new SecurityProperties(SecurityProperties.Mode.JWT, false, List.of(), ISSUER, false),
            Clock.fixed(NOW, ZoneOffset.UTC),
            new ApiProblemFactory());

    @Test
    void qualifiedLearnerGetsTypedNoStoreResult() {
        when(service.recommend(any()))
                .thenReturn(AssistantTutorResult.unavailable(
                        AssistantMode.QUESTION, null, "search", List.of("SEARCH_UNAVAILABLE")));
        var response = controller.recommend(request(QUESTION), token("ai.assistant.recommend", NOW.plusSeconds(20)));
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        verify(service).recommend(any());
    }

    @Test
    void missingScopeOrExpiredTokenNeverDispatches() {
        assertThat(controller
                        .recommend(request(QUESTION), token("other", NOW.plusSeconds(20)))
                        .getStatusCode()
                        .value())
                .isEqualTo(403);
        assertThat(controller
                        .recommend(request(QUESTION), token("ai.assistant.recommend", NOW))
                        .getStatusCode()
                        .value())
                .isEqualTo(401);
        verifyNoInteractions(service);
    }

    @Test
    void rejectsActorFieldsAndDuplicateModeBeforeDispatch() {
        var token = token("ai.assistant.recommend", NOW.plusSeconds(20));
        assertThat(controller
                        .recommend(request(QUESTION.replace("{", "{\"actorId\":\"spoofed\",")), token)
                        .getStatusCode()
                        .value())
                .isEqualTo(400);
        assertThat(controller
                        .recommend(request(QUESTION.replace("{", "{\"mode\":\"CRITERIA\",")), token)
                        .getStatusCode()
                        .value())
                .isEqualTo(400);
        verifyNoInteractions(service);
    }

    @Test
    void wrongIssuerAudienceActorAndRoleNeverDispatch() {
        Instant expiry = NOW.plusSeconds(20);
        for (var badToken : List.of(
                token("https://wrong.example.test", "tutornet-api", ACTOR, "LEARNER", "ai.assistant.recommend", expiry),
                token(ISSUER, "wrong-audience", ACTOR, "LEARNER", "ai.assistant.recommend", expiry),
                token(ISSUER, "tutornet-api", "not-a-uuid", "LEARNER", "ai.assistant.recommend", expiry))) {
            assertThat(controller
                            .recommend(request(QUESTION), badToken)
                            .getStatusCode()
                            .value())
                    .isEqualTo(401);
        }
        var tutor = token(ISSUER, "tutornet-api", ACTOR, "TUTOR", "ai.assistant.recommend", expiry);
        assertThat(controller
                        .recommend(request(QUESTION), tutor)
                        .getStatusCode()
                        .value())
                .isEqualTo(403);
        verifyNoInteractions(service);
    }

    private static MockHttpServletRequest request(String body) {
        var request = new MockHttpServletRequest("POST", "/api/v1/ai/assistant/tutor-recommendations");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private static JwtAuthenticationToken token(String scope, Instant expiry) {
        return token(ISSUER, "tutornet-api", ACTOR, "LEARNER", scope, expiry);
    }

    private static JwtAuthenticationToken token(
            String issuer, String audience, String actor, String role, String scope, Instant expiry) {
        var jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .header("typ", "at+jwt")
                .issuer(issuer)
                .subject(actor)
                .audience(List.of(audience))
                .expiresAt(expiry)
                .claim("roles", List.of(role))
                .claim("scope", scope)
                .build();
        return new JwtAuthenticationToken(jwt, List.of());
    }
}
