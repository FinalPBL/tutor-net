package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantAuthenticationRequiredException;
import com.tutornet.aimatching.application.AssistantOpportunityConflictException;
import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.port.in.AssistantOpportunityChoice;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs;
import com.tutornet.aimatching.application.port.out.FollowingLookup;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.MatchingCandidate;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.domain.MatchingEvaluator;
import com.tutornet.aimatching.domain.TutorCapability;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class HttpAssistantInputs implements AssistantMatchingInputs {
    private static final int SEARCH_PAGE_SIZE = 100;
    private static final int MAX_OPPORTUNITY_BYTES = 65_536;
    private static final int MAX_LIST_BYTES = 262_144;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private final RestClient client;
    private final MatchingProperties matchingProperties;
    private final AssistantProperties assistantProperties;
    private final FollowingLookup followingLookup;

    public HttpAssistantInputs(
            RestClient platformRestClient,
            MatchingProperties matchingProperties,
            AssistantProperties assistantProperties,
            FollowingLookup followingLookup) {
        this.client = Objects.requireNonNull(platformRestClient, "platformRestClient must not be null");
        this.matchingProperties = Objects.requireNonNull(matchingProperties, "matchingProperties must not be null");
        this.assistantProperties = Objects.requireNonNull(assistantProperties, "assistantProperties must not be null");
        this.followingLookup = Objects.requireNonNull(followingLookup, "followingLookup must not be null");
    }

    @Override
    public AuthenticatedLearner requireAuthenticatedLearner() {
        return new AuthenticatedLearner(authenticateLearner().userId());
    }

    @Override
    public OpportunitySnapshot fetchOpportunity(UUID opportunityId) {
        Objects.requireNonNull(opportunityId, "opportunityId must not be null");
        ValidatedSession session = authenticateLearner();
        URI base = parseTrustedOrigin(matchingProperties.marketplaceBaseUrl(), "marketplace");
        URI target = UriComponentsBuilder.fromUri(base)
                .path("/api/v1/opportunities/{id}")
                .buildAndExpand(opportunityId)
                .toUri();
        try {
            JsonNode root = client.get()
                    .uri(target)
                    .header(HttpHeaders.AUTHORIZATION, session.bearerHeader())
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 401) {
                            throw new AssistantAuthenticationRequiredException("Marketplace rejected authentication");
                        }
                        if (status == 403) {
                            throw new AssistantAccessDeniedException("Marketplace denied access to opportunity");
                        }
                        if (status == 404 || status == 409) {
                            throw new AssistantOpportunityConflictException(
                                    "Selected opportunity is unavailable or conflicted");
                        }
                        if (status != 200) {
                            throw new MatchingDependencyUnavailableException("marketplace");
                        }
                        byte[] bytes = response.getBody().readNBytes(MAX_OPPORTUNITY_BYTES + 1);
                        if (bytes.length > MAX_OPPORTUNITY_BYTES) {
                            throw new MatchingDependencyUnavailableException("marketplace");
                        }
                        return JSON.readTree(bytes);
                    });
            if (root == null || !root.isObject()) {
                throw new MatchingDependencyUnavailableException("marketplace");
            }
            UUID parsedId = null;
            JsonNode idNode = root.path("id");
            if (!idNode.isMissingNode() && !idNode.isNull()) {
                if (!idNode.isTextual()) {
                    throw new MatchingDependencyUnavailableException("marketplace");
                }
                parsedId = MatchingEvaluator.canonicalUuid(idNode.asText())
                        .orElseThrow(() -> new MatchingDependencyUnavailableException("marketplace"));
            }
            String learnerUserId = root.path("learnerUserId").isTextual()
                    ? root.path("learnerUserId").asText()
                    : "";
            boolean hasTimePreferences = !root.path("timePreferences").isMissingNode()
                    && !root.path("timePreferences").isEmpty();
            boolean hasFeeAmount = root.path("feeAmount").isNumber();
            return new OpportunitySnapshot(
                    parsedId,
                    learnerUserId,
                    text(root, "status"),
                    text(root, "subjectId"),
                    text(root, "gradeId"),
                    text(root, "teachingMode"),
                    hasTimePreferences,
                    hasFeeAmount);
        } catch (AssistantAuthenticationRequiredException
                | AssistantAccessDeniedException
                | AssistantOpportunityConflictException
                | MatchingDependencyUnavailableException expected) {
            throw expected;
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("marketplace", failure);
        }
    }

    @Override
    public List<AssistantOpportunityChoice> fetchMyOpportunities() {
        ValidatedSession session = authenticateLearner();
        URI base = parseTrustedOrigin(matchingProperties.marketplaceBaseUrl(), "marketplace");
        URI target = UriComponentsBuilder.fromUri(base)
                .path("/api/v1/opportunities/mine")
                .build()
                .toUri();
        try {
            JsonNode root = client.get()
                    .uri(target)
                    .header(HttpHeaders.AUTHORIZATION, session.bearerHeader())
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 401) {
                            throw new AssistantAuthenticationRequiredException("Marketplace rejected authentication");
                        }
                        if (status == 403) {
                            throw new AssistantAccessDeniedException(
                                    "Marketplace denied access to owned opportunities");
                        }
                        if (status != 200) {
                            throw new MatchingDependencyUnavailableException("marketplace");
                        }
                        byte[] bytes = response.getBody().readNBytes(MAX_LIST_BYTES + 1);
                        if (bytes.length > MAX_LIST_BYTES) {
                            throw new MatchingDependencyUnavailableException("marketplace");
                        }
                        return JSON.readTree(bytes);
                    });
            if (root == null || !root.isArray()) {
                throw new MatchingDependencyUnavailableException("marketplace");
            }
            List<AssistantOpportunityChoice> choices = new ArrayList<>();
            for (JsonNode item : root) {
                if (!item.isObject()) {
                    continue;
                }
                Optional<UUID> id = item.path("id").isTextual()
                        ? MatchingEvaluator.canonicalUuid(item.path("id").asText())
                        : Optional.empty();
                Optional<UUID> ownerId = item.path("learnerUserId").isTextual()
                        ? MatchingEvaluator.canonicalUuid(
                                item.path("learnerUserId").asText())
                        : Optional.empty();
                String status = text(item, "status");
                String subjectId = text(item, "subjectId");
                String gradeId = text(item, "gradeId");
                Optional<DeliveryMode> mode = DeliveryMode.tryParse(text(item, "teachingMode"));
                if (id.isPresent()
                        && ownerId.isPresent()
                        && ownerId.get().equals(session.userId())
                        && "OPEN".equals(status)
                        && !subjectId.isBlank()
                        && !gradeId.isBlank()
                        && mode.isPresent()) {
                    choices.add(new AssistantOpportunityChoice(
                            id.get(), text(item, "title"), subjectId, gradeId, mode.get(), status));
                }
            }
            return List.copyOf(choices);
        } catch (AssistantAuthenticationRequiredException
                | AssistantAccessDeniedException
                | MatchingDependencyUnavailableException expected) {
            throw expected;
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("marketplace", failure);
        }
    }

    @Override
    public SearchTutorPage searchTutors(MatchingCriteria criteria) {
        Objects.requireNonNull(criteria, "criteria must not be null");
        ValidatedSession session = authenticateLearner();
        URI base = parseTrustedOrigin(matchingProperties.searchBaseUrl(), "search");
        UriComponentsBuilder uri = UriComponentsBuilder.fromUri(base)
                .path("/api/v1/search/tutors")
                .queryParam("subjectId", criteria.subjectId())
                .queryParam("gradeId", criteria.gradeId())
                .queryParam("size", SEARCH_PAGE_SIZE)
                .queryParam("sort", "id");
        if (criteria.deliveryMode() != DeliveryMode.BOTH) {
            uri.queryParam("mode", criteria.deliveryMode().name());
        }
        try {
            JsonNode root = client.get()
                    .uri(uri.build().encode().toUri())
                    .header(HttpHeaders.AUTHORIZATION, session.bearerHeader())
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 401) {
                            throw new AssistantAuthenticationRequiredException("Search rejected authentication");
                        }
                        if (status == 403) {
                            throw new AssistantAccessDeniedException("Search denied access");
                        }
                        if (status != 200) {
                            throw new MatchingDependencyUnavailableException("search");
                        }
                        byte[] bytes = response.getBody().readNBytes(MAX_LIST_BYTES + 1);
                        if (bytes.length > MAX_LIST_BYTES) {
                            throw new MatchingDependencyUnavailableException("search");
                        }
                        return JSON.readTree(bytes);
                    });
            if (root == null
                    || !root.isObject()
                    || !root.path("items").isArray()
                    || root.path("items").size() > SEARCH_PAGE_SIZE
                    || !root.path("page").isInt()
                    || root.path("page").intValue() != 0
                    || !root.path("size").isInt()
                    || root.path("size").intValue() < 1
                    || root.path("size").intValue() > SEARCH_PAGE_SIZE
                    || !root.path("hasNext").isBoolean()) {
                throw new MatchingDependencyUnavailableException("search");
            }
            List<MatchingCandidate> candidates = toCandidates(root.path("items"));
            return new SearchTutorPage(candidates, root.path("hasNext").booleanValue());
        } catch (AssistantAuthenticationRequiredException
                | AssistantAccessDeniedException
                | MatchingDependencyUnavailableException expected) {
            throw expected;
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("search", failure);
        }
    }

    @Override
    public Optional<Set<UUID>> followingForAuthenticatedLearner() {
        if (!matchingProperties.socialGraphTieBreakEnabled()
                || matchingProperties.socialGraphBaseUrl().isBlank()) {
            return Optional.empty();
        }
        ValidatedSession session = authenticateLearner();
        try {
            return followingLookup.findFollowing(session.bearerHeader());
        } catch (RuntimeException unavailable) {
            return Optional.empty();
        }
    }

    private ValidatedSession authenticateLearner() {
        String requiredAudience = assistantProperties.jwtAudience();
        if (requiredAudience == null || requiredAudience.isBlank()) {
            throw new MatchingDependencyUnavailableException("assistant jwt audience");
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            throw new AssistantAuthenticationRequiredException("Authenticated JWT session is required");
        }
        boolean learner = authentication.getAuthorities().stream()
                .anyMatch(authority ->
                        "ROLE_LEARNER".equals(authority.getAuthority()) || "LEARNER".equals(authority.getAuthority()));
        if (!learner) {
            throw new AssistantAccessDeniedException("LEARNER role is required for assistant recommendations");
        }
        List<String> audiences = jwt.getToken().getAudience();
        if (audiences == null || !audiences.contains(requiredAudience)) {
            throw new AssistantAccessDeniedException("JWT audience is not authorized for assistant recommendations");
        }
        UUID userId = MatchingEvaluator.canonicalUuid(jwt.getToken().getSubject())
                .orElseThrow(() -> new AssistantAccessDeniedException(
                        "Canonical learner UUID subject is required for assistant recommendations"));
        String tokenValue = jwt.getToken().getTokenValue();
        if (tokenValue == null || tokenValue.isBlank()) {
            throw new AssistantAuthenticationRequiredException("Bearer token is missing");
        }
        return new ValidatedSession(userId, "Bearer " + tokenValue);
    }

    private static URI parseTrustedOrigin(String rawBaseUrl, String dependency) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            throw new MatchingDependencyUnavailableException(dependency);
        }
        try {
            URI base = URI.create(rawBaseUrl);
            if (!("http".equals(base.getScheme()) || "https".equals(base.getScheme()))
                    || base.getHost() == null
                    || base.getUserInfo() != null
                    || base.getQuery() != null
                    || base.getFragment() != null
                    || !base.getPath().isEmpty()) {
                throw new MatchingDependencyUnavailableException(dependency);
            }
            return base;
        } catch (IllegalArgumentException invalidUri) {
            throw new MatchingDependencyUnavailableException(dependency, invalidUri);
        }
    }

    private static List<MatchingCandidate> toCandidates(JsonNode items) {
        List<MatchingCandidate> candidates = new ArrayList<>();
        for (JsonNode candidate : items) {
            if (!candidate.isObject()) {
                throw new MatchingDependencyUnavailableException("search");
            }
            String tutorId = requiredUuid(candidate, "id");
            JsonNode profile = candidate.path("profile");
            if (!profile.isObject()
                    || !profile.path("fullName").isTextual()
                    || !profile.path("areaIds").isArray()
                    || !profile.path("modes").isArray()
                    || !profile.path("rates").isArray()
                    || !uuidArray(profile.path("areaIds"))
                    || !modeArray(profile.path("modes"))
                    || !rateArray(profile.path("rates"))) {
                throw new MatchingDependencyUnavailableException("search");
            }
            List<TutorCapability> capabilities = new ArrayList<>();
            JsonNode skills = candidate.path("skills");
            if (!skills.isMissingNode() && !skills.isObject()) {
                throw new MatchingDependencyUnavailableException("search");
            }
            JsonNode capabilitiesNode = skills.path("capabilities");
            if (!capabilitiesNode.isMissingNode() && !capabilitiesNode.isArray()) {
                throw new MatchingDependencyUnavailableException("search");
            }
            if (capabilitiesNode.isArray()) {
                for (JsonNode item : capabilitiesNode) {
                    if (!item.isObject()
                            || !item.path("gradeIds").isArray()
                            || !item.path("skillIds").isArray()) {
                        throw new MatchingDependencyUnavailableException("search");
                    }
                    String subjectId = requiredUuid(item, "subjectId");
                    JsonNode gradeIdsNode = item.path("gradeIds");
                    JsonNode skillIdsNode = item.path("skillIds");
                    if (!uuidArray(gradeIdsNode) || !uuidArray(skillIdsNode)) {
                        throw new MatchingDependencyUnavailableException("search");
                    }
                    List<String> gradeIds = new ArrayList<>();
                    gradeIdsNode.forEach(gradeId -> gradeIds.add(gradeId.asText()));
                    capabilities.add(new TutorCapability(subjectId, gradeIds));
                }
            }
            List<String> modes = new ArrayList<>();
            JsonNode modesNode = profile.path("modes");
            modesNode.forEach(mode -> modes.add(mode.asText()));
            candidates.add(new MatchingCandidate(tutorId, capabilities, modes));
        }
        return List.copyOf(candidates);
    }

    private static String requiredUuid(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual()
                || MatchingEvaluator.canonicalUuid(value.asText()).isEmpty()) {
            throw new MatchingDependencyUnavailableException("search");
        }
        return value.asText();
    }

    private static boolean uuidArray(JsonNode node) {
        if (!node.isArray()) {
            return false;
        }
        for (JsonNode value : node) {
            if (!value.isTextual()
                    || MatchingEvaluator.canonicalUuid(value.asText()).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean modeArray(JsonNode node) {
        if (!node.isArray()) {
            return false;
        }
        for (JsonNode value : node) {
            if (!value.isTextual() || !("ONLINE".equals(value.asText()) || "OFFLINE".equals(value.asText()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean objectArray(JsonNode node) {
        if (!node.isArray()) {
            return false;
        }
        for (JsonNode value : node) {
            if (!value.isObject()) {
                return false;
            }
        }
        return true;
    }

    private static boolean rateArray(JsonNode node) {
        if (!node.isArray()) {
            return false;
        }
        for (JsonNode rate : node) {
            if (!rate.isObject()
                    || !rate.path("amount").isNumber()
                    || !rate.path("currency").isTextual()
                    || !rate.path("billingUnit").isTextual()
                    || !validRateAmount(rate.path("amount").decimalValue())
                    || !rate.path("currency").asText().matches("[A-Z]{3}")
                    || !("HOUR".equals(rate.path("billingUnit").asText())
                            || "SESSION".equals(rate.path("billingUnit").asText())
                            || "MONTH".equals(rate.path("billingUnit").asText()))) {
                return false;
            }
        }
        return true;
    }

    private static boolean validRateAmount(BigDecimal amount) {
        return amount.compareTo(BigDecimal.ZERO) >= 0
                && amount.compareTo(new BigDecimal("999999999999.99")) <= 0
                && amount.remainder(new BigDecimal("0.01")).signum() == 0;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }

    private record ValidatedSession(UUID userId, String bearerHeader) {}
}
