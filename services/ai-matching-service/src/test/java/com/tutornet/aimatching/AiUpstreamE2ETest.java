package com.tutornet.aimatching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Opt-in real-local driver; Marketplace/Search and the AI service must already be running under W132. */
@Tag("local-e2e")
class AiUpstreamE2ETest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void realMarketplaceSearchRecommendationsAndLearnerAuthorization() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("TUTORNET_LOCAL_E2E")));
        String baseUrl = required("AI_BASE_URL");
        String opportunityId = required("LOCAL_E2E_AI_OPPORTUNITY_ID");
        String expectedTutorId = required("LOCAL_E2E_AI_EXPECTED_TUTOR_ID");
        String learnerJwt = required("LOCAL_E2E_AI_LEARNER_JWT");
        String nonLearnerJwt = required("LOCAL_E2E_AI_NON_LEARNER_JWT");
        String body = "{\"opportunityId\":\"" + opportunityId + "\",\"limit\":20}";

        HttpResponse<String> learner = post(baseUrl, learnerJwt, body);
        assertThat(learner.statusCode()).isEqualTo(200);
        JsonNode result = JSON.readTree(learner.body());
        assertThat(result.path("contractVersion").asText()).isEqualTo("ai-matching-v1");
        assertThat(result.path("eligibilityPolicyVersion").asText()).isEqualTo("eligibility-v1");
        assertThat(result.path("items").isArray()).isTrue();
        assertThat(result.path("unavailableReasons").isArray()).isTrue();
        assertThat(result.path("items").size()).isGreaterThan(0);
        assertThat(result.path("items").findValuesAsText("tutorId")).contains(expectedTutorId);
        for (JsonNode item : result.path("items")) {
            assertThat(item.path("decision").asText()).isEqualTo("ELIGIBLE");
            assertThat(item.path("rankKey").isArray()).isTrue();
        }

        HttpResponse<String> nonLearner = post(baseUrl, nonLearnerJwt, body);
        assertThat(nonLearner.statusCode()).isEqualTo(403);
    }

    @Test
    void closedOpportunityProducesHonestEmptyResult() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("TUTORNET_LOCAL_E2E")));
        String closedOpportunity = System.getenv("LOCAL_E2E_AI_CLOSED_OPPORTUNITY_ID");
        assumeTrue(closedOpportunity != null && !closedOpportunity.isBlank());
        HttpResponse<String> response = post(
                required("AI_BASE_URL"), required("LOCAL_E2E_AI_LEARNER_JWT"),
                "{\"opportunityId\":\"" + closedOpportunity + "\",\"limit\":20}");
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode result = JSON.readTree(response.body());
        assertThat(result.path("items").isArray()).isTrue();
        assertThat(result.path("items").size()).isZero();
        assertThat(result.path("unavailableReasons").isArray()).isTrue();
    }

    private static HttpResponse<String> post(String baseUrl, String jwt, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/v1/ai/matching/recommendations"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + jwt)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " is required for local E2E");
        return value;
    }
}
