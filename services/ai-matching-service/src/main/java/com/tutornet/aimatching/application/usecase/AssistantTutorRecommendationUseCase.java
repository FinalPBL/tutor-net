package com.tutornet.aimatching.application.usecase;

import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantOpportunityConflictException;
import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.port.in.AssistantCriteria;
import com.tutornet.aimatching.application.port.in.AssistantMode;
import com.tutornet.aimatching.application.port.in.AssistantOpportunityChoice;
import com.tutornet.aimatching.application.port.in.AssistantTutorRecommendations;
import com.tutornet.aimatching.application.port.in.AssistantTutorRequest;
import com.tutornet.aimatching.application.port.in.AssistantTutorResult;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs.AuthenticatedLearner;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs.OpportunitySnapshot;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs.SearchTutorPage;
import com.tutornet.aimatching.application.port.out.MatchingInputs.ModelOrder;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser.ParsedQuestionConstraints;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.domain.MatchingCandidate;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.domain.MatchingEvaluator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AssistantTutorRecommendationUseCase implements AssistantTutorRecommendations {
    private final AssistantMatchingInputs inputs;
    private final QuestionConstraintParser questionParser;

    public AssistantTutorRecommendationUseCase(
            AssistantMatchingInputs inputs, QuestionConstraintParser questionParser) {
        this.inputs = Objects.requireNonNull(inputs, "inputs must not be null");
        this.questionParser = Objects.requireNonNull(questionParser, "questionParser must not be null");
    }

    @Override
    public AssistantTutorResult recommend(AssistantTutorRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        return switch (request) {
            case AssistantTutorRequest.QuestionRequest questionRequest -> recommendForOpportunity(questionRequest);
            case AssistantTutorRequest.CriteriaRequest criteriaRequest -> recommendForCriteria(criteriaRequest);
        };
    }

    @Override
    public List<AssistantOpportunityChoice> listSelectableOpportunities() {
        inputs.requireAuthenticatedLearner();
        return inputs.fetchMyOpportunities();
    }

    private AssistantTutorResult recommendForOpportunity(AssistantTutorRequest.QuestionRequest request) {
        AuthenticatedLearner learner;
        try {
            learner = inputs.requireAuthenticatedLearner();
        } catch (MatchingDependencyUnavailableException unavailable) {
            return AssistantTutorResult.unavailable(
                    AssistantMode.QUESTION,
                    request.selectedOpportunityId(),
                    "none",
                    List.of("CONFIGURATION_UNAVAILABLE"));
        }

        OpportunitySnapshot opportunity;
        try {
            opportunity = inputs.fetchOpportunity(request.selectedOpportunityId());
        } catch (MatchingDependencyUnavailableException unavailable) {
            return AssistantTutorResult.unavailable(
                    AssistantMode.QUESTION,
                    request.selectedOpportunityId(),
                    "marketplace",
                    List.of("MARKETPLACE_UNAVAILABLE"));
        }

        if (opportunity == null || opportunity.id() == null) {
            return AssistantTutorResult.unavailable(
                    AssistantMode.QUESTION,
                    request.selectedOpportunityId(),
                    "marketplace",
                    List.of("MARKETPLACE_UNAVAILABLE"));
        }

        if (!opportunity.id().equals(request.selectedOpportunityId())) {
            throw new AssistantOpportunityConflictException("Opportunity identifier mismatch");
        }

        Optional<UUID> ownerId = MatchingEvaluator.canonicalUuid(opportunity.learnerUserId());
        if (ownerId.isEmpty() || !ownerId.get().equals(learner.userId())) {
            throw new AssistantAccessDeniedException("Authenticated learner does not own the selected opportunity");
        }

        if (!"OPEN".equals(opportunity.status())) {
            throw new AssistantOpportunityConflictException("Selected opportunity is not OPEN");
        }

        List<String> opportunityValidationErrors =
                validateRawCriteria(opportunity.subjectId(), opportunity.gradeId(), opportunity.teachingMode());
        if (!opportunityValidationErrors.isEmpty()) {
            return AssistantTutorResult.clarificationRequired(
                    AssistantMode.QUESTION,
                    request.selectedOpportunityId(),
                    "marketplace",
                    opportunityValidationErrors,
                    "Selected opportunity is missing required matching criteria; provide explicit criteria.");
        }

        MatchingCriteria opportunityCriteria = new MatchingCriteria(
                opportunity.subjectId(),
                opportunity.gradeId(),
                DeliveryMode.tryParse(opportunity.teachingMode()).orElseThrow());

        boolean hasQuestion = request.question() != null && !request.question().isBlank();
        MatchingCriteria effectiveCriteria;
        if (request.useSelectedCriteriaOnly()) {
            if (hasQuestion) {
                return AssistantTutorResult.clarificationRequired(
                        AssistantMode.QUESTION,
                        request.selectedOpportunityId(),
                        "marketplace",
                        List.of("AMBIGUOUS_QUESTION_WITH_KNOWN_CRITERIA_ONLY"),
                        "Clear the free-text question to run against the selected opportunity criteria, or submit typed criteria.");
            }
            effectiveCriteria = opportunityCriteria;
        } else {
            if (!hasQuestion) {
                return AssistantTutorResult.clarificationRequired(
                        AssistantMode.QUESTION,
                        request.selectedOpportunityId(),
                        "marketplace",
                        List.of("QUESTION_OR_EXPLICIT_CRITERIA_REQUIRED"),
                        "Provide explicit criteria or explicitly choose the selected opportunity's known criteria.");
            }
            ParsedQuestionConstraints parsed =
                    questionParser.parse(request.question(), opportunityCriteria, request.externalProviderConsent());
            if (parsed == null) {
                return AssistantTutorResult.clarificationRequired(
                        AssistantMode.QUESTION,
                        request.selectedOpportunityId(),
                        "marketplace",
                        List.of("UNSUPPORTED_QUESTION_CONSTRAINTS"),
                        "Unable to parse the question safely; provide explicit criteria or use the selected opportunity criteria.");
            }
            Optional<AssistantTutorResult> clarification =
                    validateAndClarifyParsed(request, parsed, opportunityCriteria);
            if (clarification.isPresent()) {
                return clarification.get();
            }
            DeliveryMode effectiveMode = parsed.requestedDeliveryMode()
                    .flatMap(DeliveryMode::tryParse)
                    .orElse(opportunityCriteria.deliveryMode());
            effectiveCriteria =
                    new MatchingCriteria(opportunityCriteria.subjectId(), opportunityCriteria.gradeId(), effectiveMode);
        }

        List<String> unavailableReasons = new ArrayList<>();
        if (!opportunity.hasTimePreferences()) {
            unavailableReasons.add("AVAILABILITY_TIMEZONE_UNAVAILABLE");
        }
        if (opportunity.hasFeeAmount()) {
            unavailableReasons.add("FEE_CURRENCY_UNAVAILABLE");
        }

        return executeSearchAndRank(
                AssistantMode.QUESTION,
                request.selectedOpportunityId(),
                effectiveCriteria,
                request.limit(),
                unavailableReasons,
                "marketplace,search",
                opportunity.title());
    }

    private AssistantTutorResult recommendForCriteria(AssistantTutorRequest.CriteriaRequest request) {
        try {
            inputs.requireAuthenticatedLearner();
        } catch (MatchingDependencyUnavailableException unavailable) {
            return AssistantTutorResult.unavailable(
                    AssistantMode.CRITERIA, null, "none", List.of("CONFIGURATION_UNAVAILABLE"));
        }

        AssistantCriteria raw = request.criteria();
        List<String> validationCodes = validateRawCriteria(raw.subjectId(), raw.gradeId(), raw.deliveryMode());
        if (!validationCodes.isEmpty()) {
            return AssistantTutorResult.clarificationRequired(
                    AssistantMode.CRITERIA,
                    null,
                    "none",
                    validationCodes,
                    "Provide valid subjectId, gradeId, and deliveryMode (ONLINE, OFFLINE, or BOTH).");
        }

        MatchingCriteria effectiveCriteria = new MatchingCriteria(
                raw.subjectId(),
                raw.gradeId(),
                DeliveryMode.tryParse(raw.deliveryMode()).orElseThrow());

        return executeSearchAndRank(
                AssistantMode.CRITERIA, null, effectiveCriteria, request.limit(), List.of(), "search", "");
    }

    private Optional<AssistantTutorResult> validateAndClarifyParsed(
            AssistantTutorRequest.QuestionRequest request,
            ParsedQuestionConstraints parsed,
            MatchingCriteria opportunityCriteria) {
        return switch (parsed.status()) {
            case PARSER_DISABLED -> {
                List<String> codes = new ArrayList<>();
                codes.add("QUESTION_PARSER_DISABLED");
                for (String extra : parsed.unsupportedConstraintCodes()) {
                    if (!codes.contains(extra)) {
                        codes.add(extra);
                    }
                }
                yield Optional.of(
                        AssistantTutorResult.clarificationRequired(
                                AssistantMode.QUESTION,
                                request.selectedOpportunityId(),
                                "marketplace",
                                codes,
                                "Question parsing is disabled; submit typed criteria or explicitly run using the selected opportunity's known criteria."));
            }
            case CONSENT_REQUIRED ->
                Optional.of(
                        AssistantTutorResult.clarificationRequired(
                                AssistantMode.QUESTION,
                                request.selectedOpportunityId(),
                                "marketplace",
                                List.of("EXTERNAL_PROVIDER_CONSENT_REQUIRED"),
                                "External question parsing requires explicit consent and egress approval; submit typed criteria instead."));
            case EGRESS_NOT_APPROVED ->
                Optional.of(
                        AssistantTutorResult.clarificationRequired(
                                AssistantMode.QUESTION,
                                request.selectedOpportunityId(),
                                "marketplace",
                                List.of("EXTERNAL_PARSER_EGRESS_UNAPPROVED"),
                                "External parser egress is not approved; submit typed criteria or use the selected opportunity's known criteria."));
            case UNSUPPORTED -> {
                List<String> codes = parsed.unsupportedConstraintCodes().isEmpty()
                        ? List.of("UNSUPPORTED_QUESTION_CONSTRAINTS")
                        : parsed.unsupportedConstraintCodes();
                yield Optional.of(
                        AssistantTutorResult.clarificationRequired(
                                AssistantMode.QUESTION,
                                request.selectedOpportunityId(),
                                "marketplace",
                                codes,
                                "The question includes unsupported constraints; provide typed criteria or clarify the request."));
            }
            case PARSED -> {
                if (parsed.requiresExternalProvider() && !request.externalProviderConsent()) {
                    yield Optional.of(AssistantTutorResult.clarificationRequired(
                            AssistantMode.QUESTION,
                            request.selectedOpportunityId(),
                            "marketplace",
                            List.of("EXTERNAL_PROVIDER_CONSENT_REQUIRED"),
                            "External question parsing requires explicit consent."));
                }
                List<String> codes = new ArrayList<>(parsed.unsupportedConstraintCodes());
                if (parsed.requestedSubjectId().isPresent()
                        && !parsed.requestedSubjectId().get().equals(opportunityCriteria.subjectId())) {
                    codes.add("INCOMPATIBLE_SUBJECT_ID");
                }
                if (parsed.requestedGradeId().isPresent()
                        && !parsed.requestedGradeId().get().equals(opportunityCriteria.gradeId())) {
                    codes.add("INCOMPATIBLE_GRADE_ID");
                }
                if (parsed.requestedDeliveryMode().isPresent()) {
                    String rawMode = parsed.requestedDeliveryMode().get();
                    Optional<DeliveryMode> parsedMode = DeliveryMode.tryParse(rawMode);
                    if (parsedMode.isEmpty()) {
                        codes.add("UNSUPPORTED_DELIVERY_MODE");
                    } else if (opportunityCriteria.deliveryMode().isLoosening(parsedMode.get())) {
                        codes.add("CANNOT_LOOSEN_DELIVERY_MODE");
                    } else if (!opportunityCriteria.deliveryMode().canNarrowTo(parsedMode.get())) {
                        codes.add("INCOMPATIBLE_DELIVERY_MODE");
                    }
                }
                if (!codes.isEmpty()) {
                    yield Optional.of(
                            AssistantTutorResult.clarificationRequired(
                                    AssistantMode.QUESTION,
                                    request.selectedOpportunityId(),
                                    "marketplace",
                                    codes,
                                    "Requested constraints conflict with or are unsupported for the selected opportunity; clarify or use CRITERIA mode."));
                }
                yield Optional.empty();
            }
        };
    }

    private AssistantTutorResult executeSearchAndRank(
            AssistantMode mode,
            UUID selectedOpportunityId,
            MatchingCriteria criteria,
            int limit,
            List<String> baseUnavailableReasons,
            String observedSources,
            String opportunityTitle) {
        SearchTutorPage page;
        try {
            page = inputs.searchTutors(criteria);
        } catch (MatchingDependencyUnavailableException unavailable) {
            return AssistantTutorResult.unavailable(
                    mode, selectedOpportunityId, observedSources, List.of("SEARCH_UNAVAILABLE"));
        }

        if (page == null) {
            return AssistantTutorResult.unavailable(
                    mode, selectedOpportunityId, observedSources, List.of("SEARCH_UNAVAILABLE"));
        }

        List<String> unavailableReasons = new ArrayList<>(baseUnavailableReasons);
        if (page.hasNext()) {
            unavailableReasons.add("INCOMPLETE_SEARCH_RESULTS");
            return AssistantTutorResult.unavailable(mode, selectedOpportunityId, observedSources, unavailableReasons);
        }
        List<MatchingCandidate> eligible = MatchingEvaluator.filterEligible(criteria, page.candidates());
        if (eligible.isEmpty()) {
            return AssistantTutorResult.noMatches(
                    mode, selectedOpportunityId, criteria, observedSources, unavailableReasons);
        }

        Optional<Set<UUID>> following = inputs.followingForAuthenticatedLearner();
        Optional<ModelOrder> modelOrder = Optional.empty();
        if (mode == AssistantMode.QUESTION && inputs.modelRankingEnabled() && eligible.size() > 1) {
            Map<String, String> eligibleBios = new HashMap<>();
            for (MatchingCandidate candidate : eligible) {
                String bio = page.publicBios().get(candidate.tutorId());
                if (bio != null) {
                    eligibleBios.put(candidate.tutorId(), bio);
                }
            }
            if (eligibleBios.size() == eligible.size()) {
                modelOrder = inputs.rankEligibleBios(opportunityTitle, criteria, eligibleBios)
                        .filter(order -> order.positions().keySet().equals(eligibleBios.keySet()));
            }
            if (modelOrder.isEmpty()) {
                unavailableReasons.add("E5_RANKING_UNAVAILABLE");
            }
        }
        List<EligibleMatch> ranked = MatchingEvaluator.rankAndLimit(
                criteria,
                eligible,
                following,
                modelOrder.map(ModelOrder::positions).orElseGet(Map::of),
                limit);
        Map<String, String> revisions = modelOrder
                .map(order -> Map.of("observedSources", observedSources, "e5Revision", order.revision()))
                .orElseGet(() -> Map.of("observedSources", observedSources));
        return AssistantTutorResult.matches(
                mode, selectedOpportunityId, criteria, revisions, true, ranked, unavailableReasons);
    }

    private static List<String> validateRawCriteria(String subjectId, String gradeId, String deliveryMode) {
        List<String> codes = new ArrayList<>();
        if (subjectId == null || subjectId.isBlank()) {
            codes.add("MISSING_SUBJECT_ID");
        } else if (MatchingEvaluator.canonicalUuid(subjectId).isEmpty()) {
            codes.add("INVALID_SUBJECT_ID");
        }
        if (gradeId == null || gradeId.isBlank()) {
            codes.add("MISSING_GRADE_ID");
        } else if (MatchingEvaluator.canonicalUuid(gradeId).isEmpty()) {
            codes.add("INVALID_GRADE_ID");
        }
        if (DeliveryMode.tryParse(deliveryMode).isEmpty()) {
            codes.add("UNSUPPORTED_DELIVERY_MODE");
        }
        return codes;
    }
}
