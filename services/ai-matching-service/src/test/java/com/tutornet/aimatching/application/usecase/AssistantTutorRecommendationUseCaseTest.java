package com.tutornet.aimatching.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantOpportunityConflictException;
import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.port.in.AssistantCriteria;
import com.tutornet.aimatching.application.port.in.AssistantMode;
import com.tutornet.aimatching.application.port.in.AssistantOpportunityChoice;
import com.tutornet.aimatching.application.port.in.AssistantOutcome;
import com.tutornet.aimatching.application.port.in.AssistantTutorRequest;
import com.tutornet.aimatching.application.port.in.AssistantTutorResult;
import com.tutornet.aimatching.application.port.out.AssistantMatchingInputs;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser.ParsedQuestionConstraints;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.domain.MatchingCandidate;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.domain.TutorCapability;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AssistantTutorRecommendationUseCaseTest {
    private static final UUID OPPORTUNITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID LEARNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID OTHER_LEARNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000099");
    private static final String SUBJECT_ID = "00000000-0000-4000-8000-000000000010";
    private static final String GRADE_ID = "00000000-0000-4000-8000-000000000011";
    private static final String TUTOR_A = "10000000-0000-0000-0000-000000000001";
    private static final String TUTOR_B = "10000000-0000-0000-0000-000000000002";

    @Test
    void questionModeDeniesNonOwnerWith403BeforeParserSearchOrGraph() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(OTHER_LEARNER_ID.toString(), "BOTH"));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.disabled(List.of()));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        assertThatThrownBy(() -> useCase.recommend(
                        new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "prefer online", false)))
                .isInstanceOf(AssistantAccessDeniedException.class)
                .extracting(ex -> ((AssistantAccessDeniedException) ex).statusCode())
                .isEqualTo(403);

        assertThat(inputs.opportunityCalls.get()).isEqualTo(1);
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
        assertThat(parser.calls.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not-a-uuid", "1-1-1-1-1"})
    void questionModeDeniesMissingOrNonCanonicalOwnerWith403BeforeDownstream(String owner) {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(owner, "ONLINE"));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.disabled(List.of()));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY_ID, 10)))
                .isInstanceOf(AssistantAccessDeniedException.class);

        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
        assertThat(parser.calls.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLOSED", "CANCELLED", ""})
    void questionModeRejectsNonOpenOpportunityWith409BeforeParserSearchOrGraph(String status) {
        StubInputs inputs = new StubInputs()
                .withOpportunity(new AssistantMatchingInputs.OpportunitySnapshot(
                        OPPORTUNITY_ID, LEARNER_ID.toString(), status, SUBJECT_ID, GRADE_ID, "ONLINE", true, false));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.disabled(List.of()));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        assertThatThrownBy(() -> useCase.recommend(
                        new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "prefer online", false)))
                .isInstanceOf(AssistantOpportunityConflictException.class)
                .extracting(ex -> ((AssistantOpportunityConflictException) ex).statusCode())
                .isEqualTo(409);

        assertThat(inputs.opportunityCalls.get()).isEqualTo(1);
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
        assertThat(parser.calls.get()).isZero();
    }

    @Test
    void parserDisabledNeverSilentlyIgnoresQuestionAndReturnsClarificationWithoutDownstream() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(LEARNER_ID.toString(), "BOTH"));
        CountingParser parser =
                new CountingParser(ParsedQuestionConstraints.disabled(List.of("EXTERNAL_PARSER_EGRESS_UNAPPROVED")));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "only online tutors under 200k", true));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.mode()).isEqualTo(AssistantMode.QUESTION);
        assertThat(result.selectedOpportunityId()).isEqualTo(OPPORTUNITY_ID);
        assertThat(result.clarificationCodes())
                .containsExactly("QUESTION_PARSER_DISABLED", "EXTERNAL_PARSER_EGRESS_UNAPPROVED");
        assertThat(result.items()).isEmpty();
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void explicitSelectedCriteriaModeRefusesToSilentlyIgnoreNonBlankQuestion() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(LEARNER_ID.toString(), "ONLINE"));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.disabled(List.of()));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "only evenings", false, true, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.clarificationCodes()).containsExactly("AMBIGUOUS_QUESTION_WITH_KNOWN_CRITERIA_ONLY");
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void parsedPreferenceCanNarrowBothToOnlineAndUsesSharedEligibilityAndRanking() {
        StubInputs inputs = new StubInputs()
                .withOpportunity(openOpportunity(LEARNER_ID.toString(), "BOTH"))
                .withSearchPage(new AssistantMatchingInputs.SearchTutorPage(
                        List.of(
                                candidate(TUTOR_A, SUBJECT_ID, GRADE_ID, "ONLINE"),
                                candidate(TUTOR_B, SUBJECT_ID, GRADE_ID, "ONLINE"),
                                candidate("10000000-0000-0000-0000-000000000003", SUBJECT_ID, GRADE_ID, "OFFLINE")),
                        false))
                .withFollowing(Optional.of(Set.of(UUID.fromString(TUTOR_B))));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.parsed(
                Optional.empty(), Optional.empty(), Optional.of("ONLINE"), List.of(), false));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result =
                useCase.recommend(new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "online only", false, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.complete()).isTrue();
        assertThat(result.appliedCriteria()).isEqualTo(new MatchingCriteria(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE));
        assertThat(inputs.lastCriteria).isEqualTo(new MatchingCriteria(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE));
        assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_B, TUTOR_A);
        assertThat(result.items().get(0).rankKey())
                .containsExactly("subject-grade", "delivery-mode", "secondary-signal", "priority-0", TUTOR_B);
    }

    @Test
    void parsedPreferenceCannotLoosenStoredOpportunityModeFromOnlineToBoth() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(LEARNER_ID.toString(), "ONLINE"));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.parsed(
                Optional.empty(), Optional.empty(), Optional.of("BOTH"), List.of(), false));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "either online or offline", false));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.clarificationCodes()).containsExactly("CANNOT_LOOSEN_DELIVERY_MODE");
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void parsedIncompatibleOrUnsupportedHardConstraintsClarifyWithoutDownstreamCalls() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(LEARNER_ID.toString(), "ONLINE"));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.parsed(
                Optional.of("physics"),
                Optional.of("12"),
                Optional.of("OFFLINE"),
                List.of("UNSUPPORTED_BUDGET_CONSTRAINT"),
                false));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "offline physics grade 12 cheap", false));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.clarificationCodes())
                .containsExactly(
                        "UNSUPPORTED_BUDGET_CONSTRAINT",
                        "INCOMPATIBLE_SUBJECT_ID",
                        "INCOMPATIBLE_GRADE_ID",
                        "INCOMPATIBLE_DELIVERY_MODE");
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void externalParserRequiresBothConsentAndSeparateEgressApproval() {
        StubInputs inputs = new StubInputs().withOpportunity(openOpportunity(LEARNER_ID.toString(), "BOTH"));

        AssistantTutorRecommendationUseCase consentBlocked = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.consentRequired()));
        AssistantTutorResult withoutConsent = consentBlocked.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "prefer online", false));
        assertThat(withoutConsent.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(withoutConsent.clarificationCodes()).containsExactly("EXTERNAL_PROVIDER_CONSENT_REQUIRED");

        AssistantTutorRecommendationUseCase egressBlocked = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.egressNotApproved()));
        AssistantTutorResult withoutEgress = egressBlocked.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "prefer online", true));
        assertThat(withoutEgress.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(withoutEgress.clarificationCodes()).containsExactly("EXTERNAL_PARSER_EGRESS_UNAPPROVED");

        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void criteriaModeIsStandaloneEphemeralAndReturnsCompleteNoMatchesWhenHasNextFalse() {
        StubInputs inputs =
                new StubInputs().withSearchPage(new AssistantMatchingInputs.SearchTutorPage(List.of(), false));
        CountingParser parser = new CountingParser(ParsedQuestionConstraints.disabled(List.of()));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(inputs, parser);

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.NO_MATCHES);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.complete()).isTrue();
        assertThat(result.mode()).isEqualTo(AssistantMode.CRITERIA);
        assertThat(result.selectedOpportunityId()).isNull();
        assertThat(result.sourceRevisions()).containsEntry("observedSources", "search");
        assertThat(inputs.opportunityCalls.get()).isZero();
        assertThat(inputs.myOpportunitiesCalls.get()).isZero();
        assertThat(inputs.searchCalls.get()).isEqualTo(1);
        assertThat(inputs.followingCalls.get()).isZero();
        assertThat(parser.calls.get()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"OFFLINE", "ONLINE"})
    void incompleteSearchFailsClosedEvenWithAnEligibleTutor(String candidateMode) {
        StubInputs inputs = new StubInputs()
                .withSearchPage(new AssistantMatchingInputs.SearchTutorPage(
                        List.of(candidate(TUTOR_A, SUBJECT_ID, GRADE_ID, candidateMode)), true));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.disabled(List.of())));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.complete()).isFalse();
        assertThat(result.items()).isEmpty();
        assertThat(result.unavailableReasons()).containsExactly("INCOMPLETE_SEARCH_RESULTS");
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void criteriaModeClarifiesInvalidOrMissingFieldsBeforeAnyDownstreamCall() {
        StubInputs inputs = new StubInputs();
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.disabled(List.of())));

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.CriteriaRequest(new AssistantCriteria("", "1\n2", "HYBRID"), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.clarificationCodes())
                .containsExactly("MISSING_SUBJECT_ID", "INVALID_GRADE_ID", "UNSUPPORTED_DELIVERY_MODE");
        assertThat(inputs.opportunityCalls.get()).isZero();
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void criteriaModeRejectsNonUuidIdentifiersBeforeSearch() {
        StubInputs inputs = new StubInputs();
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.disabled(List.of())));

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.CriteriaRequest(AssistantCriteria.of("math", "1", DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.clarificationCodes()).containsExactly("INVALID_SUBJECT_ID", "INVALID_GRADE_ID");
        assertThat(inputs.searchCalls.get()).isZero();
    }

    @Test
    void dependencyOutageMapsTo503UnavailableOutcome() {
        StubInputs inputs = new StubInputs().failOpportunityWithUnavailable();
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.disabled(List.of())));

        AssistantTutorResult result =
                useCase.recommend(AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY_ID, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("MARKETPLACE_UNAVAILABLE");
        assertThat(inputs.searchCalls.get()).isZero();
    }

    @Test
    void mineChooserListsOwnedOpenOpportunitiesOnlyWithoutCallingSearchOrGraph() {
        AssistantOpportunityChoice choice = new AssistantOpportunityChoice(
                OPPORTUNITY_ID, "Math 1", SUBJECT_ID, GRADE_ID, DeliveryMode.BOTH, "OPEN");
        StubInputs inputs = new StubInputs().withMyOpportunities(List.of(choice));
        AssistantTutorRecommendationUseCase useCase = new AssistantTutorRecommendationUseCase(
                inputs, new CountingParser(ParsedQuestionConstraints.disabled(List.of())));

        List<AssistantOpportunityChoice> choices = useCase.listSelectableOpportunities();

        assertThat(choices).containsExactly(choice);
        assertThat(inputs.myOpportunitiesCalls.get()).isEqualTo(1);
        assertThat(inputs.opportunityCalls.get()).isZero();
        assertThat(inputs.searchCalls.get()).isZero();
        assertThat(inputs.followingCalls.get()).isZero();
    }

    @Test
    void requestConstructorsRejectNullOrOutOfRangeInputs() {
        assertThatThrownBy(() -> new AssistantTutorRequest.QuestionRequest(null, "hi", false))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "hi", false, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AssistantTutorRequest.QuestionRequest(OPPORTUNITY_ID, "hi", false, 51))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AssistantTutorRequest.CriteriaRequest(null, 10))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new AssistantTutorRequest.CriteriaRequest(
                        AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 51))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static AssistantMatchingInputs.OpportunitySnapshot openOpportunity(String owner, String mode) {
        return new AssistantMatchingInputs.OpportunitySnapshot(
                OPPORTUNITY_ID, owner, "OPEN", SUBJECT_ID, GRADE_ID, mode, true, false);
    }

    private static MatchingCandidate candidate(String id, String subjectId, String gradeId, String mode) {
        return new MatchingCandidate(id, List.of(new TutorCapability(subjectId, List.of(gradeId))), List.of(mode));
    }

    private static final class CountingParser implements QuestionConstraintParser {
        private final ParsedQuestionConstraints response;
        private final AtomicInteger calls = new AtomicInteger();

        private CountingParser(ParsedQuestionConstraints response) {
            this.response = response;
        }

        @Override
        public ParsedQuestionConstraints parse(
                String question, MatchingCriteria opportunityCriteria, boolean externalProviderConsent) {
            calls.incrementAndGet();
            return response;
        }
    }

    private static final class StubInputs implements AssistantMatchingInputs {
        private final AtomicInteger opportunityCalls = new AtomicInteger();
        private final AtomicInteger myOpportunitiesCalls = new AtomicInteger();
        private final AtomicInteger searchCalls = new AtomicInteger();
        private final AtomicInteger followingCalls = new AtomicInteger();

        private OpportunitySnapshot opportunity;
        private boolean failOpportunityUnavailable;
        private List<AssistantOpportunityChoice> myOpportunities = List.of();
        private SearchTutorPage searchPage = new SearchTutorPage(List.of(), false);
        private Optional<Set<UUID>> following = Optional.empty();
        private MatchingCriteria lastCriteria;

        StubInputs withOpportunity(OpportunitySnapshot opportunity) {
            this.opportunity = opportunity;
            return this;
        }

        StubInputs failOpportunityWithUnavailable() {
            this.failOpportunityUnavailable = true;
            return this;
        }

        StubInputs withMyOpportunities(List<AssistantOpportunityChoice> choices) {
            this.myOpportunities = choices;
            return this;
        }

        StubInputs withSearchPage(SearchTutorPage page) {
            this.searchPage = page;
            return this;
        }

        StubInputs withFollowing(Optional<Set<UUID>> following) {
            this.following = following;
            return this;
        }

        @Override
        public AuthenticatedLearner requireAuthenticatedLearner() {
            return new AuthenticatedLearner(LEARNER_ID);
        }

        @Override
        public OpportunitySnapshot fetchOpportunity(UUID opportunityId) {
            opportunityCalls.incrementAndGet();
            if (failOpportunityUnavailable) {
                throw new MatchingDependencyUnavailableException("marketplace");
            }
            return opportunity;
        }

        @Override
        public List<AssistantOpportunityChoice> fetchMyOpportunities() {
            myOpportunitiesCalls.incrementAndGet();
            return myOpportunities;
        }

        @Override
        public SearchTutorPage searchTutors(MatchingCriteria criteria) {
            searchCalls.incrementAndGet();
            this.lastCriteria = criteria;
            return searchPage;
        }

        @Override
        public Optional<Set<UUID>> followingForAuthenticatedLearner() {
            followingCalls.incrementAndGet();
            return following;
        }
    }
}
