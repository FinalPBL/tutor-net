package com.tutornet.aimatching.application;

import com.tutornet.aimatching.application.port.in.MatchingRecommendations;
import com.tutornet.aimatching.application.port.out.MatchingInputs;
import com.tutornet.aimatching.application.port.out.MatchingInputs.ModelOrder;
import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.domain.MatchingCandidate;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.domain.MatchingEvaluator;
import com.tutornet.aimatching.domain.TutorCapability;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class MatchingService implements MatchingRecommendations {
    private final MatchingInputs inputs;

    public MatchingService(MatchingInputs inputs) {
        this.inputs = inputs;
    }

    @Override
    public Map<String, Object> recommend(UUID opportunityId, int limit) {
        JsonNode opportunity = inputs.opportunity(opportunityId);
        String status = text(opportunity, "status");
        List<String> unavailable = new ArrayList<>();
        if (!"OPEN".equals(status)) {
            return response(List.of(), unavailable, "marketplace", Optional.empty());
        }
        if (opportunity.path("timePreferences").isMissingNode()
                || opportunity.path("timePreferences").isEmpty()) {
            unavailable.add("AVAILABILITY_TIMEZONE_UNAVAILABLE");
        }
        if (opportunity.path("feeAmount").isNumber()) {
            unavailable.add("FEE_CURRENCY_UNAVAILABLE");
        }

        MatchingCriteria criteria = MatchingCriteria.tryParse(
                        text(opportunity, "subjectId"), text(opportunity, "gradeId"), text(opportunity, "teachingMode"))
                .orElseThrow(() -> new MatchingDependencyUnavailableException("marketplace matching criteria", null));
        JsonNode page = inputs.tutors(opportunity);

        List<MatchingCandidate> eligible = MatchingEvaluator.filterEligible(criteria, toCandidates(page.path("items")));
        Optional<Set<UUID>> following = eligible.isEmpty() ? Optional.empty() : inputs.followingForOwner(opportunity);
        boolean modelRequested = eligible.size() >= 2 && inputs.modelRankingEnabledForOwner(opportunity);
        Optional<ModelOrder> modelOrder = modelRequested
                ? inputs.modelOrderForOwner(opportunity, eligibleBios(page.path("items"), eligible))
                : Optional.empty();
        if (modelRequested && modelOrder.isEmpty()) unavailable.add("E5_RANKING_UNAVAILABLE");
        List<EligibleMatch> ranked = MatchingEvaluator.rankAndLimit(
                criteria,
                eligible,
                following,
                modelOrder.map(ModelOrder::positions).orElseGet(Map::of),
                limit);
        List<Map<String, Object>> items =
                ranked.stream().map(MatchingService::toItem).toList();
        return response(items, unavailable, "marketplace,search", modelOrder);
    }

    private static Map<String, String> eligibleBios(JsonNode items, List<MatchingCandidate> eligible) {
        Set<String> ids = eligible.stream().map(MatchingCandidate::tutorId).collect(Collectors.toSet());
        Map<String, String> bios = new LinkedHashMap<>();
        for (JsonNode item : items) {
            String id = text(item, "id");
            if (!ids.contains(id)) continue;
            JsonNode bio = item.path("profile").path("bio");
            if (!bio.isTextual() || bios.putIfAbsent(id, bio.asText().strip()) != null) return Map.of();
        }
        return bios.size() == eligible.size() ? bios : Map.of();
    }

    private static List<MatchingCandidate> toCandidates(JsonNode items) {
        List<MatchingCandidate> candidates = new ArrayList<>();
        for (JsonNode candidate : items) {
            String tutorId = text(candidate, "id");
            JsonNode skills = candidate.path("skills");
            JsonNode capabilityNodes = skills.path("capabilities");
            if ((!skills.isMissingNode() && !skills.isObject())
                    || (!capabilityNodes.isMissingNode() && !capabilityNodes.isArray())) {
                throw invalidCandidateEvidence();
            }
            List<TutorCapability> capabilities = new ArrayList<>();
            for (JsonNode item : capabilityNodes) {
                JsonNode subjectId = item.path("subjectId");
                if (!subjectId.isTextual()) {
                    throw invalidCandidateEvidence();
                }
                capabilities.add(new TutorCapability(subjectId.asText(), eligibilityValues(item.path("gradeIds"))));
            }
            candidates.add(new MatchingCandidate(
                    tutorId,
                    capabilities,
                    eligibilityValues(candidate.path("profile").path("modes"))));
        }
        return candidates;
    }

    private static List<String> eligibilityValues(JsonNode array) {
        if (!array.isArray()) throw invalidCandidateEvidence();
        List<String> values = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isTextual()) throw invalidCandidateEvidence();
            values.add(item.asText());
        }
        return values;
    }

    private static MatchingDependencyUnavailableException invalidCandidateEvidence() {
        return new MatchingDependencyUnavailableException("complete search candidate page", null);
    }

    private static Map<String, Object> toItem(EligibleMatch match) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("tutorId", match.tutorId());
        item.put("decision", match.decision());
        item.put(
                "reasons",
                match.reasons().stream()
                        .map(reason -> Map.of("code", reason.code(), "evidence", reason.evidence()))
                        .toList());
        item.put("rankKey", match.rankKey());
        return item;
    }

    private static Map<String, Object> response(
            List<Map<String, Object>> items,
            List<String> unavailable,
            String sources,
            Optional<ModelOrder> modelOrder) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("contractVersion", "ai-matching-v1");
        response.put("eligibilityPolicyVersion", "eligibility-v1");
        response.put(
                "sourceRevisions",
                modelOrder
                        .map(order -> Map.of("observedSources", sources, "e5Revision", order.revision()))
                        .orElseGet(() -> Map.of("observedSources", sources)));
        response.put("items", items);
        response.put("unavailableReasons", unavailable);
        return response;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
