package com.tutornet.aimatching.application;

import com.tutornet.aimatching.application.port.in.MatchingRecommendations;
import com.tutornet.aimatching.application.port.out.MatchingInputs;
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
            return response(List.of(), unavailable, "marketplace");
        }
        if (opportunity.path("timePreferences").isMissingNode()
                || opportunity.path("timePreferences").isEmpty()) {
            unavailable.add("AVAILABILITY_TIMEZONE_UNAVAILABLE");
        }
        if (opportunity.path("feeAmount").isNumber()) {
            unavailable.add("FEE_CURRENCY_UNAVAILABLE");
        }

        JsonNode page = inputs.tutors(opportunity);
        Optional<MatchingCriteria> criteria = MatchingCriteria.tryParse(
                text(opportunity, "subjectId"), text(opportunity, "gradeId"), text(opportunity, "teachingMode"));
        if (criteria.isEmpty()) {
            return response(List.of(), unavailable, "marketplace,search");
        }

        List<MatchingCandidate> eligible =
                MatchingEvaluator.filterEligible(criteria.get(), toCandidates(page.path("items")));
        Optional<Set<UUID>> following = eligible.isEmpty() ? Optional.empty() : inputs.followingForOwner(opportunity);
        List<EligibleMatch> ranked = MatchingEvaluator.rankAndLimit(criteria.get(), eligible, following, limit);
        List<Map<String, Object>> items =
                ranked.stream().map(MatchingService::toItem).toList();
        return response(items, unavailable, "marketplace,search");
    }

    private static List<MatchingCandidate> toCandidates(JsonNode items) {
        List<MatchingCandidate> candidates = new ArrayList<>();
        for (JsonNode candidate : items) {
            String tutorId = text(candidate, "id");
            List<TutorCapability> capabilities = new ArrayList<>();
            for (JsonNode item : candidate.path("skills").path("capabilities")) {
                List<String> gradeIds = new ArrayList<>();
                for (JsonNode gradeId : item.path("gradeIds")) {
                    if (gradeId.isValueNode()) {
                        gradeIds.add(gradeId.asText());
                    }
                }
                capabilities.add(new TutorCapability(text(item, "subjectId"), gradeIds));
            }
            List<String> modes = new ArrayList<>();
            for (JsonNode mode : candidate.path("profile").path("modes")) {
                if (mode.isValueNode()) {
                    modes.add(mode.asText());
                }
            }
            candidates.add(new MatchingCandidate(tutorId, capabilities, modes));
        }
        return candidates;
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
            List<Map<String, Object>> items, List<String> unavailable, String sources) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("contractVersion", "ai-matching-v1");
        response.put("eligibilityPolicyVersion", "eligibility-v1");
        response.put("sourceRevisions", Map.of("observedSources", sources));
        response.put("items", items);
        response.put("unavailableReasons", unavailable);
        return response;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
