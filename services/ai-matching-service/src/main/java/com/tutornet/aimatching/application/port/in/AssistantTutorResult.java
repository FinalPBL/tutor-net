package com.tutornet.aimatching.application.port.in;

import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.domain.MatchingCriteria;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record AssistantTutorResult(
        AssistantOutcome outcome,
        int statusCode,
        AssistantMode mode,
        String contractVersion,
        String eligibilityPolicyVersion,
        Map<String, String> sourceRevisions,
        boolean complete,
        List<EligibleMatch> items,
        List<String> unavailableReasons,
        List<String> clarificationCodes,
        String clarificationMessage,
        UUID selectedOpportunityId,
        MatchingCriteria appliedCriteria) {
    public static final String CONTRACT_VERSION = "ai-assistant-matching-v1";
    public static final String ELIGIBILITY_POLICY_VERSION = "eligibility-v1";

    public AssistantTutorResult {
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(mode, "mode must not be null");
        Objects.requireNonNull(contractVersion, "contractVersion must not be null");
        Objects.requireNonNull(eligibilityPolicyVersion, "eligibilityPolicyVersion must not be null");
        sourceRevisions = sourceRevisions == null ? Map.of() : Map.copyOf(sourceRevisions);
        items = items == null ? List.of() : List.copyOf(items);
        unavailableReasons = unavailableReasons == null ? List.of() : List.copyOf(unavailableReasons);
        clarificationCodes = clarificationCodes == null ? List.of() : List.copyOf(clarificationCodes);
        clarificationMessage = clarificationMessage == null ? "" : clarificationMessage;
    }

    public static AssistantTutorResult matches(
            AssistantMode mode,
            UUID selectedOpportunityId,
            MatchingCriteria appliedCriteria,
            String observedSources,
            boolean complete,
            List<EligibleMatch> items,
            List<String> unavailableReasons) {
        return new AssistantTutorResult(
                AssistantOutcome.MATCHES,
                200,
                mode,
                CONTRACT_VERSION,
                ELIGIBILITY_POLICY_VERSION,
                Map.of("observedSources", observedSources),
                complete,
                items,
                unavailableReasons,
                List.of(),
                "",
                selectedOpportunityId,
                appliedCriteria);
    }

    public static AssistantTutorResult noMatches(
            AssistantMode mode,
            UUID selectedOpportunityId,
            MatchingCriteria appliedCriteria,
            String observedSources,
            List<String> unavailableReasons) {
        return new AssistantTutorResult(
                AssistantOutcome.NO_MATCHES,
                200,
                mode,
                CONTRACT_VERSION,
                ELIGIBILITY_POLICY_VERSION,
                Map.of("observedSources", observedSources),
                true,
                List.of(),
                unavailableReasons,
                List.of(),
                "",
                selectedOpportunityId,
                appliedCriteria);
    }

    public static AssistantTutorResult clarificationRequired(
            AssistantMode mode,
            UUID selectedOpportunityId,
            String observedSources,
            List<String> clarificationCodes,
            String clarificationMessage) {
        return new AssistantTutorResult(
                AssistantOutcome.CLARIFICATION_REQUIRED,
                200,
                mode,
                CONTRACT_VERSION,
                ELIGIBILITY_POLICY_VERSION,
                Map.of("observedSources", observedSources),
                false,
                List.of(),
                List.of(),
                clarificationCodes,
                clarificationMessage,
                selectedOpportunityId,
                null);
    }

    public static AssistantTutorResult unavailable(
            AssistantMode mode, UUID selectedOpportunityId, String observedSources, List<String> unavailableReasons) {
        return new AssistantTutorResult(
                AssistantOutcome.UNAVAILABLE,
                503,
                mode,
                CONTRACT_VERSION,
                ELIGIBILITY_POLICY_VERSION,
                Map.of("observedSources", observedSources),
                false,
                List.of(),
                unavailableReasons,
                List.of(),
                "",
                selectedOpportunityId,
                null);
    }
}
