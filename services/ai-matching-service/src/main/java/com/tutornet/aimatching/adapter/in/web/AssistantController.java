package com.tutornet.aimatching.adapter.in.web;

import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantAuthenticationRequiredException;
import com.tutornet.aimatching.application.AssistantOpportunityConflictException;
import com.tutornet.aimatching.application.port.in.AssistantCriteria;
import com.tutornet.aimatching.application.port.in.AssistantTutorRecommendations;
import com.tutornet.aimatching.application.port.in.AssistantTutorRequest;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.MatchingEvaluator;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import com.tutornet.aimatching.platform.configuration.SecurityProperties;
import com.tutornet.aimatching.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.util.Arrays;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
@ConditionalOnProperty(prefix = "matching.assistant", name = "http-enabled", havingValue = "true")
public class AssistantController {
    private static final String SCOPE = "ai.assistant.recommend";
    private static final int MAX_BODY_BYTES = 8192;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    private final AssistantTutorRecommendations service;
    private final AssistantProperties properties;
    private final SecurityProperties security;
    private final Clock clock;
    private final ApiProblemFactory problems;

    public AssistantController(
            AssistantTutorRecommendations service,
            AssistantProperties properties,
            SecurityProperties security,
            Clock clock,
            ApiProblemFactory problems) {
        this.service = service;
        this.properties = properties;
        this.security = security;
        this.clock = clock;
        this.problems = problems;
    }

    @PostMapping(value = "/api/v1/ai/assistant/tutor-recommendations", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> recommend(HttpServletRequest request, Principal principal) {
        if (security.mode() != SecurityProperties.Mode.JWT
                || security.jwtIssuerUri() == null
                || security.jwtIssuerUri().isBlank()
                || properties.jwtAudience().isBlank()) {
            return problem(request, 503, "ASSISTANT_AUTH_UNAVAILABLE", "Assistant authentication is unavailable");
        }
        try {
            authorize(principal);
            AssistantTutorRequest input;
            try {
                byte[] bytes = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
                if (bytes.length > MAX_BODY_BYTES) {
                    return problem(request, 413, "ASSISTANT_REQUEST_TOO_LARGE", "Assistant request exceeds 8192 bytes");
                }
                input = decode(JSON.readTree(bytes));
            } catch (IOException | JacksonException | IllegalArgumentException invalid) {
                return problem(request, 400, "VALIDATION_ERROR", "Invalid Assistant request");
            }
            var result = service.recommend(input);
            return ResponseEntity.status(result.statusCode())
                    .cacheControl(CacheControl.noStore())
                    .body(result);
        } catch (AssistantAuthenticationRequiredException failure) {
            return problem(request, 401, "UNAUTHORIZED", "A valid bearer token is required");
        } catch (AssistantAccessDeniedException failure) {
            return problem(request, 403, "FORBIDDEN", "Assistant access is denied");
        } catch (AssistantOpportunityConflictException failure) {
            return problem(request, 409, "CONFLICT", "Selected opportunity is unavailable");
        }
    }

    private void authorize(Principal principal) {
        if (!(principal instanceof JwtAuthenticationToken authenticated) || !authenticated.isAuthenticated()) {
            throw new AssistantAuthenticationRequiredException("Valid bearer token required");
        }
        var token = authenticated.getToken();
        var now = clock.instant();
        if (token.getIssuer() == null
                || !security.jwtIssuerUri().equals(token.getIssuer().toExternalForm())
                || token.getExpiresAt() == null
                || !now.isBefore(token.getExpiresAt())
                || (token.getNotBefore() != null && now.isBefore(token.getNotBefore()))
                || token.getAudience() == null
                || !token.getAudience().contains(properties.jwtAudience())
                || MatchingEvaluator.canonicalUuid(token.getSubject()).isEmpty()) {
            throw new AssistantAuthenticationRequiredException("Invalid bearer claims");
        }
        if (!(token.getClaims().get("roles") instanceof Collection<?> roles)
                || !roles.contains("LEARNER")
                || !(token.getClaims().get("scope") instanceof String scope)
                || !Arrays.asList(scope.split(" ")).contains(SCOPE)) {
            throw new AssistantAccessDeniedException("Learner role and Assistant scope required");
        }
    }

    private static AssistantTutorRequest decode(JsonNode request) {
        if (request == null || !request.isObject()) throw invalidRequest();
        JsonNode limitNode = request.path("limit");
        if (!limitNode.isMissingNode() && !limitNode.isInt()) throw invalidRequest();
        int limit = limitNode.isMissingNode() ? AssistantTutorRequest.DEFAULT_LIMIT : limitNode.intValue();
        return switch (text(request, "mode")) {
            case "QUESTION" -> question(request, limit);
            case "CRITERIA" -> criteria(request, limit);
            default -> throw invalidRequest();
        };
    }

    private static AssistantTutorRequest question(JsonNode request, int limit) {
        requireFields(
                request,
                Set.of(
                        "mode",
                        "selectedOpportunityId",
                        "question",
                        "useSelectedCriteriaOnly",
                        "externalProviderConsent",
                        "limit"));
        UUID opportunity = id(request, "selectedOpportunityId");
        boolean known = flag(request, "useSelectedCriteriaOnly");
        boolean consent = flag(request, "externalProviderConsent");
        if (known) {
            if (request.has("question") || consent) throw invalidRequest();
            return AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(opportunity, limit);
        }
        return new AssistantTutorRequest.QuestionRequest(opportunity, text(request, "question"), consent, false, limit);
    }

    private static AssistantTutorRequest criteria(JsonNode request, int limit) {
        requireFields(request, Set.of("mode", "criteria", "limit"));
        JsonNode criteria = request.path("criteria");
        requireFields(criteria, Set.of("subjectId", "gradeId", "deliveryMode"));
        return new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(
                        id(criteria, "subjectId").toString(),
                        id(criteria, "gradeId").toString(),
                        DeliveryMode.tryParse(text(criteria, "deliveryMode"))
                                .orElseThrow(AssistantController::invalidRequest)),
                limit);
    }

    private static void requireFields(JsonNode node, Set<String> allowed) {
        if (!node.isObject() || !allowed.containsAll(node.propertyNames())) throw invalidRequest();
    }

    private static UUID id(JsonNode node, String key) {
        return MatchingEvaluator.canonicalUuid(text(node, key)).orElseThrow(AssistantController::invalidRequest);
    }

    private static String text(JsonNode node, String key) {
        var value = node.path(key);
        if (!value.isTextual() || value.asText().isBlank()) throw invalidRequest();
        return value.asText();
    }

    private static boolean flag(JsonNode node, String key) {
        var value = node.path(key);
        if (!value.isMissingNode() && !value.isBoolean()) throw invalidRequest();
        return !value.isMissingNode() && value.booleanValue();
    }

    private static IllegalArgumentException invalidRequest() {
        return new IllegalArgumentException("Invalid Assistant request");
    }

    private ResponseEntity<?> problem(HttpServletRequest request, int status, String code, String detail) {
        var response = ResponseEntity.status(status)
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (status == 401) response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return response.body(problems.create(
                HttpStatusCode.valueOf(status), "assistant-error", "Assistant request failed", detail, code, request));
    }
}
