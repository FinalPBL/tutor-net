package com.tutornet.aimatching.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.tutornet.aimatching.adapter.out.parser.DisabledQuestionConstraintParser;
import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantAuthenticationRequiredException;
import com.tutornet.aimatching.application.AssistantOpportunityConflictException;
import com.tutornet.aimatching.application.port.in.AssistantCriteria;
import com.tutornet.aimatching.application.port.in.AssistantOpportunityChoice;
import com.tutornet.aimatching.application.port.in.AssistantOutcome;
import com.tutornet.aimatching.application.port.in.AssistantTutorRequest;
import com.tutornet.aimatching.application.port.in.AssistantTutorResult;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.application.usecase.AssistantTutorRecommendationUseCase;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.EligibleMatch;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AssistantHttpAdapterTest {
    private static final UUID OPPORTUNITY = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_OPPORTUNITY = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final String MARKETPLACE = "http://marketplace.test";
    private static final String SEARCH = "http://search.test";
    private static final String SOCIAL_GRAPH = "http://social-graph.test";
    private static final String AUDIENCE = "tutornet-api";
    private static final String LEARNER = "00000000-0000-0000-0000-000000000002";
    private static final String OTHER_LEARNER = "00000000-0000-0000-0000-000000000099";
    private static final String SUBJECT_ID = "00000000-0000-4000-8000-000000000010";
    private static final String GRADE_ID = "00000000-0000-4000-8000-000000000011";
    private static final String TUTOR_A = "10000000-0000-0000-0000-000000000001";
    private static final String TUTOR_B = "10000000-0000-0000-0000-000000000002";
    private static final String E5_REVISION = "fd1525a9fd15316a2d503bf26ab031a61d056e98";

    private MockRestServiceServer server;
    private AssistantTutorRecommendationUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, true, SOCIAL_GRAPH),
                new AssistantProperties(AUDIENCE, false, false));
        authenticate(LEARNER, "ROLE_LEARNER", List.of(AUDIENCE));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void ownerMismatchOnOpenOpportunityReturns403WithZeroSearchAndZeroGraphRequests() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(
                        opportunityJson(OPPORTUNITY, OTHER_LEARNER, "OPEN", "ONLINE"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10)))
                .isInstanceOf(AssistantAccessDeniedException.class)
                .extracting(ex -> ((AssistantAccessDeniedException) ex).statusCode())
                .isEqualTo(403);

        server.verify();
    }

    @Test
    void nonOpenOwnedOpportunityReturns409WithZeroSearchAndZeroGraphRequests() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        opportunityJson(OPPORTUNITY, LEARNER, "CLOSED", "ONLINE"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10)))
                .isInstanceOf(AssistantOpportunityConflictException.class)
                .extracting(ex -> ((AssistantOpportunityConflictException) ex).statusCode())
                .isEqualTo(409);

        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"id\":null,", "\"id\":7,", "\"id\":\"not-a-uuid\","})
    void malformedOpportunityIdFailsClosedBeforeParserSearchOrGraph(String idField) {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, true, SOCIAL_GRAPH),
                new AssistantProperties(AUDIENCE, true, true),
                (question, criteria, consent) -> {
                    throw new AssertionError("Parser must not run without a validated opportunity ID");
                });
        String body = "{"
                + idField
                + "\"learnerUserId\":\"" + LEARNER + "\",\"status\":\"OPEN\",\"subjectId\":\"" + SUBJECT_ID
                + "\",\"gradeId\":\"" + GRADE_ID
                + "\",\"teachingMode\":\"ONLINE\",\"updatedAt\":\"2026-01-01T00:00:00Z\"}";
        server.expect(ExpectedCount.twice(), requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        for (var request : List.of(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online", true),
                AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10))) {
            AssistantTutorResult result = useCase.recommend(request);

            assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
            assertThat(result.statusCode()).isEqualTo(503);
            assertThat(result.unavailableReasons()).containsExactly("MARKETPLACE_UNAVAILABLE");
        }
        server.verify();
    }

    @Test
    void missingObservedTimestampStopsBeforeSearch() {
        String body = opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "ONLINE")
                .replace("\"updatedAt\":\"2026-01-01T00:00:00Z\",", "");
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        AssistantTutorResult result =
                useCase.recommend(AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10));

        assertThat(result.unavailableReasons()).containsExactly("MARKETPLACE_UNAVAILABLE");
        assertThat(result.items()).isEmpty();
        server.verify();
    }

    @Test
    void wrongJwtAudienceReturns403BeforeAnyDownstreamRequest() {
        authenticate(LEARNER, "ROLE_LEARNER", List.of("other-service"));

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10)))
                .isInstanceOf(AssistantAccessDeniedException.class)
                .extracting(ex -> ((AssistantAccessDeniedException) ex).statusCode())
                .isEqualTo(403);

        server.verify();
    }

    @Test
    void nonLearnerRoleReturns403BeforeAnyDownstreamRequest() {
        authenticate(LEARNER, "ROLE_TUTOR", List.of(AUDIENCE));

        assertThatThrownBy(() -> useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                        AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10)))
                .isInstanceOf(AssistantAccessDeniedException.class);

        server.verify();
    }

    @Test
    void unauthenticatedCallerReturns401BeforeAnyDownstreamRequest() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                        AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10)))
                .isInstanceOf(AssistantAuthenticationRequiredException.class)
                .extracting(ex -> ((AssistantAuthenticationRequiredException) ex).statusCode())
                .isEqualTo(401);

        server.verify();
    }

    @Test
    void blankConfiguredJwtAudienceFailsClosedAs503BeforeAnyDownstreamRequest() {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""), new AssistantProperties("", false, false));

        AssistantTutorResult result =
                useCase.recommend(AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("CONFIGURATION_UNAVAILABLE");
        server.verify();
    }

    @Test
    void parserOffWithQuestionReturnsClarificationAfterSingleOwnerValidatedMarketplaceGet() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(
                        withSuccess(opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "BOTH"), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online tutors", false));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.clarificationCodes()).containsExactly("QUESTION_PARSER_DISABLED");
        server.verify();
    }

    @Test
    void ownerModeExplicitCriteriaUsesSharedEligibilityAndOptionalFollowingTieBreak() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "ONLINE"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(
                        searchPage(tutor(TUTOR_A, "ONLINE", "1"), tutor(TUTOR_B, "ONLINE", "1")),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(
                        "{\"items\":[\"" + TUTOR_B + "\"],\"page\":0,\"size\":100,\"hasNext\":false}",
                        MediaType.APPLICATION_JSON));

        AssistantTutorResult result =
                useCase.recommend(AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.complete()).isTrue();
        assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_B, TUTOR_A);
        assertThat(result.toString()).doesNotContain("following", "followed", "relationship");
        server.verify();
    }

    @Test
    void criteriaModeIsReadOnlyEphemeralWithZeroMarketplaceCalls() {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""),
                new AssistantProperties(AUDIENCE, false, false));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(searchPage(tutor(TUTOR_A, "OFFLINE", "1")), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.BOTH), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.complete()).isTrue();
        assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_A);
        server.verify();
    }

    @Test
    void followsOpaquePitCursorAndRanksCandidatesOnlyAfterTerminalPage() {
        String firstRequest = expectFirstPitPage();
        String lastTutor = "10000000-0000-0000-0000-000000000101";
        server.expect(requestTo(firstRequest + "&cursor=opaque%2B%26%3D%25"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(
                        snapshotPage(101, "null", tutor(lastTutor, "ONLINE", "1")), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.statusCode()).isEqualTo(200);
        assertThat(result.complete()).isTrue();
        assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_A, lastTutor);
        server.verify();
    }

    @Test
    void expiredPitAfterFirstPageReturnsUnavailableWithoutPartialCandidatesOrRetry() {
        String firstRequest = expectFirstPitPage();
        server.expect(requestTo(firstRequest + "&cursor=opaque%2B%26%3D%25"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withStatus(HttpStatus.GONE));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.complete()).isFalse();
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        assertThat(result.items()).isEmpty();
        server.verify();
    }

    private String expectFirstPitPage() {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""),
                new AssistantProperties(AUDIENCE, false, false));
        String firstRequest = SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId=" + GRADE_ID
                + "&size=100&sort=id&mode=ONLINE";
        String[] firstPage = IntStream.rangeClosed(1, 100)
                .mapToObj(index ->
                        tutor("10000000-0000-0000-0000-%012d".formatted(index), index == 1 ? "ONLINE" : "OFFLINE", "1"))
                .toArray(String[]::new);
        server.expect(requestTo(firstRequest))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(snapshotPage(101, "\"opaque+&=%\"", firstPage), MediaType.APPLICATION_JSON));
        return firstRequest;
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 409})
    void marketplaceMissingOrConflictedMapsTo409(int status) {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withStatus(HttpStatus.valueOf(status)));

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10)))
                .isInstanceOf(AssistantOpportunityConflictException.class)
                .extracting(ex -> ((AssistantOpportunityConflictException) ex).statusCode())
                .isEqualTo(409);

        server.verify();
    }

    @Test
    void marketplace403PropagatesAs403AndNeverMasksAs503() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> useCase.recommend(
                        AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10)))
                .isInstanceOf(AssistantAccessDeniedException.class)
                .extracting(ex -> ((AssistantAccessDeniedException) ex).statusCode())
                .isEqualTo(403);

        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"items\":[]}",
                "{\"items\":[],\"total\":1,\"nextCursor\":null}",
                "{\"items\":[],\"total\":0,\"nextCursor\":\"false\"}",
                "{\"items\":[],\"total\":0,\"nextCursor\":null} {}"
            })
    void malformedOrTrailingJsonFromSearchReturns503Unavailable(String badSearchBody) {
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(withSuccess(badSearchBody, MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        server.verify();
    }

    @Test
    void duplicateTutorIdFailsClosedBeforeReturningRecommendations() {
        String tutor = tutor(TUTOR_A, "ONLINE", "1");
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(withSuccess(searchPage(tutor, tutor), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        assertThat(result.items()).isEmpty();
        server.verify();
    }

    @Test
    void malformedCandidateObjectReturns503UnavailableInsteadOfNoMatches() {
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(withSuccess(searchPage("null"), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        server.verify();
    }

    @Test
    void incompleteCandidateObjectReturns503UnavailableInsteadOfNoMatches() {
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(withSuccess(searchPage("{\"id\":\"" + TUTOR_A + "\"}"), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}",
                "{\"amount\":\"10.00\",\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}",
                "{\"amount\":10.00,\"billingUnit\":\"HOUR\"}",
                "{\"amount\":10.00,\"currency\":\"usd\",\"billingUnit\":\"HOUR\"}",
                "{\"amount\":10.00,\"currency\":\"USD\"}",
                "{\"amount\":10.001,\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}"
            })
    void invalidRateShapeReturns503Unavailable(String rate) {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""),
                new AssistantProperties(AUDIENCE, false, false));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(
                        withSuccess(searchPage(tutorWithRate(TUTOR_A, "ONLINE", rate)), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("SEARCH_UNAVAILABLE");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"amount\":0.00,\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}",
                "{\"amount\":12.34,\"currency\":\"EUR\",\"billingUnit\":\"SESSION\"}",
                "{\"amount\":999999999999.99,\"currency\":\"VND\",\"billingUnit\":\"MONTH\"}"
            })
    void validRateShapeRemainsAvailable(String rate) {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""),
                new AssistantProperties(AUDIENCE, false, false));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=ONLINE"))
                .andRespond(
                        withSuccess(searchPage(tutorWithRate(TUTOR_A, "ONLINE", rate)), MediaType.APPLICATION_JSON));

        AssistantTutorResult result = useCase.recommend(new AssistantTutorRequest.CriteriaRequest(
                AssistantCriteria.of(SUBJECT_ID, GRADE_ID, DeliveryMode.ONLINE), 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.items()).extracting(EligibleMatch::tutorId).containsExactly(TUTOR_A);
        server.verify();
    }

    @Test
    void ownerMismatchWithQuestionStillReturns403BeforeClarificationOrDownstream() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        opportunityJson(OPPORTUNITY, OTHER_LEARNER, "OPEN", "BOTH"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> useCase.recommend(
                        new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online", false)))
                .isInstanceOf(AssistantAccessDeniedException.class)
                .extracting(ex -> ((AssistantAccessDeniedException) ex).statusCode())
                .isEqualTo(403);

        server.verify();
    }

    @Test
    void nonOpenOpportunityWithQuestionStillReturns409BeforeClarificationOrDownstream() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        opportunityJson(OPPORTUNITY, LEARNER, "CANCELLED", "BOTH"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> useCase.recommend(
                        new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online", false)))
                .isInstanceOf(AssistantOpportunityConflictException.class)
                .extracting(ex -> ((AssistantOpportunityConflictException) ex).statusCode())
                .isEqualTo(409);

        server.verify();
    }

    @Test
    void untrustedMarketplaceOriginFailsClosedAs503WithoutHttpCall() {
        useCase = buildUseCase(
                new MatchingProperties("http://marketplace.test/extra-path", SEARCH, false, ""),
                new AssistantProperties(AUDIENCE, false, false));

        AssistantTutorResult result =
                useCase.recommend(AssistantTutorRequest.QuestionRequest.usingSelectedCriteriaOnly(OPPORTUNITY, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.UNAVAILABLE);
        assertThat(result.statusCode()).isEqualTo(503);
        assertThat(result.unavailableReasons()).containsExactly("MARKETPLACE_UNAVAILABLE");
        server.verify();
    }

    @Test
    void disabledParserEnforcesConsentAndEgressApprovalWithoutExternalCalls() {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, ""), new AssistantProperties(AUDIENCE, true, false));
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(
                        withSuccess(opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "BOTH"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(
                        withSuccess(opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "BOTH"), MediaType.APPLICATION_JSON));

        AssistantTutorResult missingConsent =
                useCase.recommend(new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online", false));
        assertThat(missingConsent.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(missingConsent.clarificationCodes()).containsExactly("EXTERNAL_PROVIDER_CONSENT_REQUIRED");

        AssistantTutorResult missingEgress =
                useCase.recommend(new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer online", true));
        assertThat(missingEgress.outcome()).isEqualTo(AssistantOutcome.CLARIFICATION_REQUIRED);
        assertThat(missingEgress.clarificationCodes()).containsExactly("EXTERNAL_PARSER_EGRESS_UNAPPROVED");
        server.verify();
    }

    @Test
    void mineChooserFiltersToCallerOwnedOpenOpportunitiesWithUsableCriteriaWithoutSearchOrGraph() {
        String body = "["
                + opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "BOTH")
                + ","
                + opportunityJson(OTHER_OPPORTUNITY, LEARNER, "CLOSED", "ONLINE")
                + ","
                + opportunityJson(
                        UUID.fromString("00000000-0000-0000-0000-000000000011"), OTHER_LEARNER, "OPEN", "ONLINE")
                + ","
                + opportunityJson(UUID.fromString("00000000-0000-0000-0000-000000000012"), LEARNER, "OPEN", "ONLINE")
                        .replace(SUBJECT_ID, "invalid-subject")
                + ","
                + opportunityJson(UUID.fromString("00000000-0000-0000-0000-000000000013"), LEARNER, "OPEN", "ONLINE")
                        .replace(GRADE_ID, "invalid-grade")
                + "]";
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/mine"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        List<AssistantOpportunityChoice> choices = useCase.listSelectableOpportunities();

        assertThat(choices).hasSize(1);
        assertThat(choices.get(0).opportunityId()).isEqualTo(OPPORTUNITY);
        assertThat(choices.get(0).teachingMode()).isEqualTo(DeliveryMode.BOTH);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void narrowedQuestionRanksOnlyEligibleCandidatesAndFallsBackOnIncompleteOrder(boolean exactCoverage) {
        useCase = buildUseCase(
                new MatchingProperties(MARKETPLACE, SEARCH, false, "", 49174),
                new AssistantProperties(AUDIENCE, true, false),
                (question, criteria, consent) -> {
                    assertThat(question).isEqualTo("prefer offline");
                    assertThat(criteria.deliveryMode()).isEqualTo(DeliveryMode.BOTH);
                    return QuestionConstraintParser.ParsedQuestionConstraints.parsed(
                            Optional.empty(), Optional.empty(), Optional.of("OFFLINE"), List.of(), false);
                });

        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(
                        withSuccess(opportunityJson(OPPORTUNITY, LEARNER, "OPEN", "BOTH"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(SEARCH + "/api/v1/search/tutors/snapshot?subjectId=" + SUBJECT_ID + "&gradeId="
                        + GRADE_ID + "&size=100&sort=id&mode=OFFLINE"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(
                        searchPage(
                                tutor(TUTOR_A, "OFFLINE", GRADE_ID)
                                        .replace("\"modes\"", "\"bio\":\"General\",\"modes\""),
                                tutor(TUTOR_B, "OFFLINE", GRADE_ID)
                                        .replace("\"modes\"", "\"bio\":\"Algebra\",\"modes\""),
                                tutor("10000000-0000-0000-0000-000000000003", "ONLINE", GRADE_ID)
                                        .replace("\"modes\"", "\"bio\":\"Ineligible\",\"modes\"")),
                        MediaType.APPLICATION_JSON));
        String groups = exactCoverage ? "[[1],[0]]" : "[[1]]";
        server.expect(requestTo("http://127.0.0.1:49174/rank"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
                .andExpect(content()
                        .json(
                                "{\"query\":\"Math Help\",\"subject\":\"" + SUBJECT_ID + "\",\"grade\":\"" + GRADE_ID
                                        + "\",\"deliveryMode\":\"OFFLINE\",\"passages\":[\"General\",\"Algebra\"]}",
                                JsonCompareMode.STRICT))
                .andRespond(withSuccess(
                        "{\"revision\":\"" + E5_REVISION + "\",\"groups\":" + groups + "}",
                        MediaType.APPLICATION_JSON));

        var result = useCase.recommend(
                new AssistantTutorRequest.QuestionRequest(OPPORTUNITY, "prefer offline", false, false, 10));

        assertThat(result.outcome()).isEqualTo(AssistantOutcome.MATCHES);
        assertThat(result.complete()).isTrue();
        assertThat(result.items())
                .extracting(EligibleMatch::tutorId)
                .containsExactlyElementsOf(exactCoverage ? List.of(TUTOR_B, TUTOR_A) : List.of(TUTOR_A, TUTOR_B));
        assertThat(result.items()).allSatisfy(match -> assertThat(match.reasons())
                .extracting(com.tutornet.aimatching.domain.MatchingReason::code)
                .containsExactly("PUBLIC_PROFILE", "SUBJECT_GRADE", "DELIVERY_MODE"));
        if (exactCoverage) {
            assertThat(result.sourceRevisions()).containsEntry("e5Revision", E5_REVISION);
            assertThat(result.unavailableReasons()).doesNotContain("E5_RANKING_UNAVAILABLE");
        } else {
            assertThat(result.sourceRevisions()).doesNotContainKey("e5Revision");
            assertThat(result.unavailableReasons()).contains("E5_RANKING_UNAVAILABLE");
        }
        server.verify();
    }

    private AssistantTutorRecommendationUseCase buildUseCase(
            MatchingProperties matchingProperties, AssistantProperties assistantProperties) {
        return buildUseCase(
                matchingProperties, assistantProperties, new DisabledQuestionConstraintParser(assistantProperties));
    }

    private AssistantTutorRecommendationUseCase buildUseCase(
            MatchingProperties matchingProperties,
            AssistantProperties assistantProperties,
            QuestionConstraintParser parser) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        HttpAssistantInputs inputs = new HttpAssistantInputs(
                client,
                matchingProperties,
                assistantProperties,
                new SocialGraphFollowingAdapter(client, matchingProperties));
        return new AssistantTutorRecommendationUseCase(inputs, parser);
    }

    private static void authenticate(String subject, String role, List<String> audience) {
        Jwt jwt = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .subject(subject)
                .audience(audience)
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(role))));
    }

    private static String opportunityJson(UUID id, String owner, String status, String mode) {
        return "{\"id\":\"" + id + "\",\"title\":\"Math Help\",\"status\":\"" + status
                + "\",\"learnerUserId\":\"" + owner
                + "\",\"subjectId\":\"" + SUBJECT_ID + "\",\"gradeId\":\"" + GRADE_ID + "\",\"teachingMode\":\"" + mode
                + "\",\"updatedAt\":\"2026-01-01T00:00:00Z\",\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"09:00\",\"endTime\":\"10:00\"}]}";
    }

    private static String searchPage(String... tutors) {
        return snapshotPage(tutors.length, "null", tutors);
    }

    private static String snapshotPage(int total, String nextCursorJson, String... tutors) {
        return "{\"items\":[" + String.join(",", tutors) + "],\"total\":" + total + ",\"nextCursor\":" + nextCursorJson
                + "}";
    }

    private static String tutor(String id, String mode, String grade) {
        return tutorWithRate(id, mode, "{\"amount\":10.00,\"currency\":\"USD\",\"billingUnit\":\"HOUR\"}");
    }

    private static String tutorWithRate(String id, String mode, String rate) {
        return "{\"id\":\"" + id + "\",\"skills\":{\"capabilities\":[{\"subjectId\":\"" + SUBJECT_ID
                + "\",\"gradeIds\":[\"" + GRADE_ID
                + "\"],\"skillIds\":[]}]},\"profile\":{\"fullName\":\"Tutor\",\"areaIds\":[],\"modes\":[\"" + mode
                + "\"],\"rates\":[" + rate + "]}}";
    }
}
