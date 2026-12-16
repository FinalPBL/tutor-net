package com.tutornet.aimatching.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.MatchingService;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class MatchingServiceTest {
    private static final String MODEL = "http://127.0.0.1:8765/rank";
    private static final UUID OPPORTUNITY = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String MARKETPLACE = "http://marketplace.test";
    private static final String SEARCH = "http://search.test";
    private static final String SOCIAL_GRAPH = "http://social-graph.test";
    private static final String LEARNER = "00000000-0000-0000-0000-000000000002";
    private static final String TUTOR_A = "10000000-0000-0000-0000-000000000001";
    private static final String TUTOR_B = "10000000-0000-0000-0000-000000000002";
    private static final String TUTOR_Z = "10000000-0000-0000-0000-000000000003";

    private MockRestServiceServer server;
    private MatchingService service;

    @BeforeEach
    void setUp() {
        configure(0);
    }

    private void configure(int modelPort) {
        configure(modelPort, SEARCH);
    }

    private void configure(int modelPort, String searchOrigin) {
        configure(modelPort, MARKETPLACE, searchOrigin);
    }

    private void configure(int modelPort, String marketplaceOrigin, String searchOrigin) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        service = new MatchingService(new HttpMatchingInputs(
                builder.build(),
                new com.tutornet.aimatching.infrastructure.MatchingProperties(
                        marketplaceOrigin, searchOrigin, modelPort == 0, SOCIAL_GRAPH, modelPort),
                new SocialGraphFollowingAdapter(
                        builder.build(),
                        new com.tutornet.aimatching.infrastructure.MatchingProperties(
                                MARKETPLACE, SEARCH, true, SOCIAL_GRAPH))));
        Jwt jwt = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .claim("sub", LEARNER)
                .build();
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_LEARNER"))));
    }

    @Test
    void ownerScopedModelRanksOnlyEligiblePublicBiosWithoutSendingIdentity() {
        configure(8765);
        expectModelInputs(LEARNER);
        server.expect(requestTo(MODEL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist(
                        org.springframework.http.HttpHeaders.AUTHORIZATION))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content()
                        .json("""
                        {"query":"Algebra","passages":["Music tutor","Algebra tutor"],
                         "subject":"math","grade":"1","deliveryMode":"ONLINE"}
                        """, org.springframework.test.json.JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"revision":"fd1525a9fd15316a2d503bf26ab031a61d056e98","groups":[[1],[0]]}
                        """, MediaType.APPLICATION_JSON));
        var result = service.recommend(OPPORTUNITY, 1);
        assertThat(tutorIds(result)).containsExactly(TUTOR_B);
        assertThat(result.get("sourceRevisions"))
                .isEqualTo(Map.of(
                        "observedSources",
                        "marketplace,search",
                        "e5Revision",
                        "fd1525a9fd15316a2d503bf26ab031a61d056e98"));
        server.verify();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "TUTORNET_REAL_E5_PORT", matches = "[1-9][0-9]{0,4}")
    void realLoopbackE5RanksSyntheticSnapshotThroughMatching() throws IOException {
        int modelPort = Integer.parseInt(System.getenv("TUTORNET_REAL_E5_PORT"));
        var upstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String ownedOpportunity =
                opportunity(LEARNER).replace("\"status\"", "\"title\":\"Toán lớp 10 ôn thi đại học\",\"status\"");
        String relevantTutor = tutor(TUTOR_B, "ONLINE", "1")
                .replace("\"modes\"", "\"bio\":\"Gia sư Toán THPT chuyên luyện thi đại học và giải tích\",\"modes\"");
        String unrelatedTutor = tutor(TUTOR_A, "ONLINE", "1")
                .replace("\"modes\"", "\"bio\":\"Dạy đàn piano cơ bản cho thiếu nhi cuối tuần\",\"modes\"");
        String snapshot = searchPage(unrelatedTutor, relevantTutor, tutor(TUTOR_Z, "OFFLINE", "1"));
        upstream.createContext(
                "/api/v1/opportunities/" + OPPORTUNITY,
                exchange -> syntheticUpstreamResponse(exchange, ownedOpportunity));
        upstream.createContext(
                "/api/v1/search/tutors/snapshot", exchange -> syntheticUpstreamResponse(exchange, snapshot));
        upstream.start();
        try {
            var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .build());
            factory.setReadTimeout(Duration.ofSeconds(5));
            var client = RestClient.builder().requestFactory(factory).build();
            String origin = "http://127.0.0.1:" + upstream.getAddress().getPort();
            var properties = new MatchingProperties(origin, origin, false, "", modelPort);
            var realMatching = new MatchingService(
                    new HttpMatchingInputs(client, properties, bearer -> java.util.Optional.empty()));

            var result = realMatching.recommend(OPPORTUNITY, 10);
            assertThat(result.get("sourceRevisions"))
                    .isEqualTo(Map.of(
                            "observedSources", "marketplace,search",
                            "e5Revision", "fd1525a9fd15316a2d503bf26ab031a61d056e98"));
            assertThat(tutorIds(result)).containsExactly(TUTOR_B, TUTOR_A);
            assertThat(rankKey(result, TUTOR_B)).contains("e5-position-00");
            assertThat(rankKey(result, TUTOR_A)).contains("e5-position-01");
        } finally {
            upstream.stop(0);
        }
    }

    private static void syntheticUpstreamResponse(HttpExchange exchange, String json) throws IOException {
        try (exchange) {
            if (!"GET".equals(exchange.getRequestMethod())
                    || !"Bearer redacted-test-token"
                            .equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    @Test
    void nonOwnerIsDeniedBeforeSearchOrModel() {
        configure(8765);
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(TUTOR_Z), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        server.verify();
    }

    @Test
    void rejectsDuplicateModelOrdinalsAndKeepsBaseline() {
        configure(8765);
        expectModelInputs(LEARNER);
        server.expect(requestTo(MODEL)).andRespond(withSuccess("""
                {"revision":"fd1525a9fd15316a2d503bf26ab031a61d056e98","groups":[[1],[1]]}
                """, MediaType.APPLICATION_JSON));
        var result = service.recommend(OPPORTUNITY, 10);
        assertThat(tutorIds(result)).containsExactly(TUTOR_A, TUTOR_B);
        assertThat(result.get("sourceRevisions")).isEqualTo(Map.of("observedSources", "marketplace,search"));
        assertThat(result.get("unavailableReasons"))
                .isEqualTo(List.of("AVAILABILITY_TIMEZONE_UNAVAILABLE", "E5_RANKING_UNAVAILABLE"));
        server.verify();
    }

    @Test
    void ranksBeyondFirstSixteenEligibleTutorsBeforeApplyingLimit() {
        configure(8765);
        String[] tutors = new String[17];
        for (int index = 0; index < tutors.length; index++) {
            String id = "10000000-0000-0000-0000-%012d".formatted(index);
            tutors[index] = tutor(id, "ONLINE", "1").replace("\"modes\"", "\"bio\":\"Example tutor\",\"modes\"");
        }
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        opportunity(LEARNER).replace("\"status\"", "\"title\":\"Algebra\",\"status\""),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(searchPage(tutors), MediaType.APPLICATION_JSON));
        server.expect(requestTo(MODEL)).andRespond(withSuccess("""
                {"revision":"fd1525a9fd15316a2d503bf26ab031a61d056e98",
                 "groups":[[16],[0,1,2,3,4,5,6,7,8,9,10,11,12,13,14,15]]}
                """, MediaType.APPLICATION_JSON));
        assertThat(tutorIds(service.recommend(OPPORTUNITY, 1))).containsExactly("10000000-0000-0000-0000-000000000016");
        server.verify();
    }

    private void expectModelInputs(String owner) {
        expectModelInputs(owner, false);
    }

    @Test
    void refusesIncompleteSnapshotWithoutInvokingModel() {
        configure(8765);
        expectModelInputs(LEARNER, true);
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("complete search candidate page dependency is unavailable");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"items\":[]}",
                "{\"total\":1,\"nextCursor\":null,\"items\":[]}",
                "{\"total\":401,\"nextCursor\":null,\"items\":[]}",
                "{\"total\":0,\"nextCursor\":\"false\",\"items\":[]}"
            })
    void rejectsMissingOrWrongSearchPageMetadata(String page) {
        expectSearchPage(page);
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("complete search candidate page dependency is unavailable");
        server.verify();
    }

    @Test
    void refusesDuplicateTutorIdsEvenIfOneRowWouldFailEligibility() {
        expectSearchPage(searchPage(tutor(TUTOR_A, "ONLINE", "1"), tutor(TUTOR_A, "OFFLINE", "1")));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("complete search candidate page dependency is unavailable");
        server.verify();
    }

    @Test
    void completeEmptySearchPageReturnsNoMatches() {
        expectSearchPage(searchPage());
        assertThat(tutorIds(service.recommend(OPPORTUNITY, 10))).isEmpty();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"modes", "gradeIds", "capabilities"})
    void rejectsSnapshotWithObjectValuedEligibilityArray(String field) {
        configure(8765);
        String malformed = tutor(TUTOR_B, "ONLINE", "1").replace("\"modes\"", "\"bio\":\"Example tutor\",\"modes\"");
        malformed = switch (field) {
            case "modes" -> malformed.replace("\"modes\":[\"ONLINE\"]", "\"modes\":{\"value\":\"ONLINE\"}");
            case "gradeIds" -> malformed.replace("\"gradeIds\":[\"1\"]", "\"gradeIds\":{\"value\":\"1\"}");
            default ->
                malformed
                        .replace("\"capabilities\":[{", "\"capabilities\":{\"value\":{")
                        .replace("}]},\"profile\"", "}}},\"profile\"");
        };
        String valid = tutor(TUTOR_A, "ONLINE", "1").replace("\"modes\"", "\"bio\":\"Another tutor\",\"modes\"");
        expectSearchPage(searchPage(valid, malformed));

        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("complete search candidate page dependency is unavailable");
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://user@marketplace.test",
                "http://marketplace.test/prefix",
                "http://marketplace.test?existing=value",
                "http://marketplace.test#fragment"
            })
    void rejectsNonOriginMarketplaceConfigurationBeforeSendingBearer(String marketplaceOrigin) {
        configure(0, marketplaceOrigin, SEARCH);

        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("marketplace dependency is not configured")
                .hasNoCause();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://user@search.test",
                "http://search.test/prefix",
                "http://search.test?existing=value",
                "http://search.test#fragment"
            })
    void rejectsNonOriginSearchConfigurationBeforeSendingBearer(String searchOrigin) {
        configure(0, searchOrigin);
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("search dependency is not configured")
                .hasNoCause();
        server.verify();
    }

    private void expectSearchPage(String response) {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private void expectModelInputs(String owner, boolean hasNext) {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        opportunity(owner).replace("\"status\"", "\"title\":\"Algebra\",\"status\""),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(
                        searchPage(
                                        tutor(TUTOR_B, "ONLINE", "1")
                                                .replace("\"modes\"", "\"bio\":\"Algebra tutor\",\"modes\""),
                                        tutor(TUTOR_A, "ONLINE", "1")
                                                .replace("\"modes\"", "\"bio\":\"Music tutor\",\"modes\""),
                                        tutor(TUTOR_Z, "OFFLINE", "1")
                                                .replace("\"modes\"", "\"bio\":\"Ineligible\",\"modes\""))
                                .replace("\"total\":3", "\"total\":" + (hasNext ? 4 : 3)),
                        MediaType.APPLICATION_JSON));
    }

    @AfterEach
    void tearDown() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void keepsOnlyExactHardEligibilityAndRanksByTutorId() {
        service = serviceWithFollowingTieBreak(false);
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"id\":\"" + OPPORTUNITY
                                + "\",\"status\":\"OPEN\",\"learnerUserId\":\"" + LEARNER
                                + "\",\"updatedAt\":\"2026-01-01T00:00:00Z\",\"subjectId\":\"math\",\"gradeId\":\"1\",\"teachingMode\":\"ONLINE\",\"timePreferences\":{\"timezone\":\"UTC\"},\"feeAmount\":100}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        searchPage(
                                tutor(TUTOR_B, "ONLINE", "1"),
                                tutor(TUTOR_A, "ONLINE", "10"),
                                tutor(TUTOR_Z, "OFFLINE", "1")),
                        MediaType.APPLICATION_JSON));

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(result.get("items"))
                .isEqualTo(List.of(Map.of(
                        "tutorId",
                        TUTOR_B,
                        "decision",
                        "ELIGIBLE",
                        "reasons",
                        List.of(
                                Map.of("code", "PUBLIC_PROFILE", "evidence", "Search returned a visible tutor profile"),
                                Map.of(
                                        "code",
                                        "SUBJECT_GRADE",
                                        "evidence",
                                        "Search capability matches subjectId and gradeId"),
                                Map.of(
                                        "code",
                                        "DELIVERY_MODE",
                                        "evidence",
                                        "Search profile mode matches the opportunity")),
                        "rankKey",
                        List.of("subject-grade", "delivery-mode", TUTOR_B))));
        assertThat(result.get("unavailableReasons")).isEqualTo(List.of("FEE_CURRENCY_UNAVAILABLE"));
        server.verify();
    }

    @Test
    void reportsMarketplaceUnavailableAsDependencyFailure() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withServerError());

        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("marketplace dependency is unavailable");
        server.verify();
    }

    @Test
    void doesNotSearchWhenOpportunityEligibilityFieldsAreMissing() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        "{\"id\":\"" + OPPORTUNITY + "\",\"status\":\"OPEN\",\"learnerUserId\":\"" + LEARNER
                                + "\",\"updatedAt\":\"2026-01-01T00:00:00Z\"}",
                        MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("marketplace matching criteria dependency is unavailable");
        server.verify();
    }

    @Test
    void malformedObservedTimestampStopsBeforeSearch() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        opportunity(LEARNER).replace("2026-01-01T00:00:00Z", "invalid"), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class);
        server.verify();
    }

    @Test
    void refusesMarketplaceResponseForAnotherOpportunity() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        opportunity(LEARNER).replace(OPPORTUNITY.toString(), TUTOR_Z), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("marketplace dependency is unavailable");
        server.verify();
    }

    @Test
    void promotesDirectlyFollowedEligibleTutorOnlyForOpportunityOwner() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        expectTwoEligibleTutors();
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.header(
                        org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer redacted-test-token"))
                .andRespond(withSuccess(userPage(List.of(TUTOR_B), 0, false), MediaType.APPLICATION_JSON));

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(tutorIds(result)).containsExactly(TUTOR_B, TUTOR_A);
        assertThat(rankKey(result, TUTOR_B))
                .isEqualTo(List.of("subject-grade", "delivery-mode", "secondary-signal", "priority-0", TUTOR_B));
        assertThat(rankKey(result, TUTOR_A))
                .isEqualTo(List.of("subject-grade", "delivery-mode", "secondary-signal", "priority-1", TUTOR_A));
        assertThat(result.toString()).doesNotContain("following", "followed", "relationship");
        server.verify();
    }

    @Test
    void followingSignalCannotPromoteAnIneligibleTutor() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(
                        searchPage(tutor(TUTOR_A, "ONLINE", "1"), tutor(TUTOR_Z, "OFFLINE", "1")),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andRespond(withSuccess(userPage(List.of(TUTOR_Z), 0, false), MediaType.APPLICATION_JSON));

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(tutorIds(result)).containsExactly(TUTOR_A);
        assertThat(rankKey(result, TUTOR_A))
                .isEqualTo(List.of("subject-grade", "delivery-mode", "secondary-signal", "priority-1", TUTOR_A));
        server.verify();
    }

    @Test
    void disabledFollowingTieBreakMakesNoSocialGraphRequestAndKeepsBaselineOrder() {
        service = serviceWithFollowingTieBreak(false);
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        expectTwoEligibleTutors();

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(tutorIds(result)).containsExactly(TUTOR_A, TUTOR_B);
        assertThat(rankKey(result, TUTOR_A)).isEqualTo(List.of("subject-grade", "delivery-mode", TUTOR_A));
        server.verify();
    }

    @Test
    void failedFollowingLookupPreservesBaselineOrder() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        expectTwoEligibleTutors();
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andRespond(withServerError());

        Map<String, Object> result = service.recommend(OPPORTUNITY, 10);

        assertThat(tutorIds(result)).containsExactly(TUTOR_A, TUTOR_B);
        assertThat(rankKey(result, TUTOR_A)).isEqualTo(List.of("subject-grade", "delivery-mode", TUTOR_A));
        server.verify();
    }

    @Test
    void malformedOrDifferentMarketplaceOwnerStopsBeforeSearchAndGraph() {
        for (String owner : List.of("", "00000000-0000-0000-0000-000000000099")) {
            server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                    .andRespond(withSuccess(opportunity(owner), MediaType.APPLICATION_JSON));
        }

        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                    .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        }
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "1-1-1-1-1", ""})
    void invalidLearnerSubjectStopsBeforeSearchEvenWhenOwnerTextMatches(String subject) {
        Jwt jwt = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .subject(subject)
                .build();
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_LEARNER"))));
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(subject), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        server.verify();
    }

    @Test
    void absentOwnerFieldStopsBeforeSearchAndGraph() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(
                        opportunity(LEARNER).replace("\"learnerUserId\":\"" + LEARNER + "\",", ""),
                        MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        server.verify();
    }

    @Test
    void nonOpenOpportunityStopsBeforeSearchAndGraph() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER).replace("OPEN", "CLOSED"), MediaType.APPLICATION_JSON));
        assertThat(tutorIds(service.recommend(OPPORTUNITY, 10))).isEmpty();
        server.verify();
    }

    @Test
    void nonLearnerStillFailsExistingAuthorizationBeforeAnyLookup() {
        Jwt jwt = Jwt.withTokenValue("redacted-test-token")
                .header("alg", "RS256")
                .subject(LEARNER)
                .build();
        org.springframework.security.core.context.SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_TUTOR"))));
        assertThatThrownBy(() -> service.recommend(OPPORTUNITY, 10))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        server.verify();
    }

    @Test
    void invalidGraphDataLeavesBaselineRankKeysUnchanged() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        expectTwoEligibleTutors();
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andRespond(withSuccess(userPage(List.of(TUTOR_B), 0, true), MediaType.APPLICATION_JSON));

        var result = service.recommend(OPPORTUNITY, 10);
        assertThat(tutorIds(result)).containsExactly(TUTOR_A, TUTOR_B);
        assertThat(rankKey(result, TUTOR_A)).containsExactly("subject-grade", "delivery-mode", TUTOR_A);
        server.verify();
    }

    @Test
    void sortsFollowedPeersByStableIdAndAppliesLimitAfterTieBreak() {
        server.expect(requestTo(MARKETPLACE + "/api/v1/opportunities/" + OPPORTUNITY))
                .andRespond(withSuccess(opportunity(LEARNER), MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(
                        searchPage(
                                tutor(TUTOR_Z, "ONLINE", "1"),
                                tutor(TUTOR_A, "ONLINE", "1"),
                                tutor(TUTOR_B, "ONLINE", "1")),
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(SOCIAL_GRAPH + "/api/v1/me/following?page=0&size=100"))
                .andRespond(withSuccess(userPage(List.of(TUTOR_Z, TUTOR_B), 0, false), MediaType.APPLICATION_JSON));
        assertThat(tutorIds(service.recommend(OPPORTUNITY, 2))).containsExactly(TUTOR_B, TUTOR_Z);
        server.verify();
    }

    private MatchingService serviceWithFollowingTieBreak(boolean enabled) {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        var properties = new com.tutornet.aimatching.infrastructure.MatchingProperties(
                MARKETPLACE, SEARCH, enabled, enabled ? SOCIAL_GRAPH : "");
        return new MatchingService(new HttpMatchingInputs(
                builder.build(), properties, new SocialGraphFollowingAdapter(builder.build(), properties)));
    }

    private void expectTwoEligibleTutors() {
        server.expect(requestTo(org.hamcrest.Matchers.startsWith(SEARCH + "/api/v1/search/tutors/snapshot?")))
                .andRespond(withSuccess(
                        searchPage(tutor(TUTOR_B, "ONLINE", "1"), tutor(TUTOR_A, "ONLINE", "1")),
                        MediaType.APPLICATION_JSON));
    }

    private static String opportunity(String owner) {
        return "{\"id\":\"" + OPPORTUNITY + "\",\"status\":\"OPEN\",\"learnerUserId\":\"" + owner
                + "\",\"updatedAt\":\"2026-01-01T00:00:00Z\",\"subjectId\":\"math\",\"gradeId\":\"1\",\"teachingMode\":\"ONLINE\",\"timePreferences\":{}}";
    }

    private static String searchPage(String... tutors) {
        String items = String.join(",", java.util.Arrays.stream(tutors).sorted().toList());
        return "{\"total\":" + tutors.length + ",\"nextCursor\":null,\"items\":[" + items + "]}";
    }

    private static String tutor(String id, String mode, String grade) {
        return "{\"id\":\"" + id + "\",\"skills\":{\"capabilities\":[{\"subjectId\":\"math\",\"gradeIds\":[\"" + grade
                + "\"]}]},\"profile\":{\"modes\":[\"" + mode + "\"]}}";
    }

    private static String userPage(List<String> ids, int page, boolean hasNext) {
        return "{\"items\":[\"" + String.join("\",\"", ids) + "\"],\"page\":" + page + ",\"size\":100,\"hasNext\":"
                + hasNext + "}";
    }

    @SuppressWarnings("unchecked")
    private static List<String> tutorIds(Map<String, Object> result) {
        return ((List<Map<String, Object>>) result.get("items"))
                .stream().map(item -> (String) item.get("tutorId")).toList();
    }

    @SuppressWarnings("unchecked")
    private static List<String> rankKey(Map<String, Object> result, String id) {
        return ((List<Map<String, Object>>) result.get("items"))
                .stream()
                        .filter(item -> id.equals(item.get("tutorId")))
                        .map(item -> (List<String>) item.get("rankKey"))
                        .findFirst()
                        .orElseThrow();
    }
}
