package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tutornet.marketplace.application.port.in.OfferServicePort;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.domain.DomainException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Whole service against real PostgreSQL: HTTP -> security -> use cases -> JPA -> Flyway schema. Tokens are
 * decoded by a mock whose subject is the token text, so "Bearer <uuid>" signs in as that user.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "platform.security.mode=JWT")
@Import(MarketplaceFlowIT.PaginationQuotaConfiguration.class)
class MarketplaceFlowIT {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private OfferServicePort offerService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RecordingQuotaEntitlementPort quota;

    private MockMvc mvc;
    private final UUID learner = UUID.randomUUID();
    private final UUID tutorA = UUID.randomUUID();
    private final UUID tutorB = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();
    private final List<UUID> learners = new ArrayList<>(List.of(learner));

    @BeforeEach
    void setUp() {
        quota.reset();
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none")
                .subject(call.getArgument(0))
                .claim("roles", List.of(learners.contains(UUID.fromString(call.getArgument(0))) ? "LEARNER" : "TUTOR"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, UUID user) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + user));
    }

    private ResultActions postJson(String path, UUID user, String json) throws Exception {
        return call(post(path).contentType(MediaType.APPLICATION_JSON).content(json), user);
    }

    /** Outbox events of one tutoring request as "type" or "type:reason", oldest first. */
    private List<String> events(String opportunityId) {
        return jdbc.queryForList(
                "SELECT event_type || coalesce(':' || (payload::jsonb -> 'payload' ->> 'reason'), '')"
                        + " FROM platform_outbox_event WHERE message_key = ? ORDER BY created_at",
                String.class,
                opportunityId);
    }

    private static String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private String createOpportunity() throws Exception {
        return createOpportunity(learner);
    }

    private String createOpportunity(UUID opportunityLearner) throws Exception {
        int before = quota.consumptionCount();
        String opportunity = id(postJson("/api/v1/opportunities", opportunityLearner, """
                        {"subjectId":"%s","gradeId":"%s","title":"Grade 10 maths","description":"Algebra help",
                         "teachingMode":"ONLINE","onlinePlatform":"Google Meet","feeAmount":150000.00,
                         "feeUnit":"SESSION","timePreferences":[
                           {"dayOfWeek":"MONDAY","startTime":"18:00","endTime":"20:00"}]}
                        """.formatted(
                                UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.learnerUserId").value(opportunityLearner.toString()))
                .andExpect(jsonPath("$.timePreferences[0].startTime").value("18:00:00")));
        assertThat(quota.consumptionCount()).isEqualTo(before + 1);
        return opportunity;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PaginationQuotaConfiguration {
        @Bean
        @Primary
        RecordingQuotaEntitlementPort paginationQuota() {
            return new RecordingQuotaEntitlementPort();
        }
    }

    static final class RecordingQuotaEntitlementPort implements QuotaEntitlementPort {
        private final Map<ConsumptionKey, Consumption> consumed = new LinkedHashMap<>();

        @Override
        public synchronized boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
            if (!"MARKETPLACE_REQUEST".equals(resourceType) && !"MARKETPLACE_OFFER".equals(resourceType)) {
                throw new AssertionError("unexpected quota resource: " + resourceType);
            }
            ConsumptionKey key = new ConsumptionKey(userId, resourceType, requestId);
            consumed.putIfAbsent(key, new Consumption(userId, requestId, resourceType, resourceId));
            return true;
        }

        @Override
        public synchronized boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
            return consumed.remove(new ConsumptionKey(userId, resourceType, requestId)) != null;
        }

        synchronized void reset() {
            consumed.clear();
        }

        synchronized int consumptionCount() {
            return consumed.size();
        }

        private record ConsumptionKey(UUID userId, String resourceType, UUID requestId) {}

        private record Consumption(UUID userId, UUID requestId, String resourceType, UUID resourceId) {}
    }

    private String offer(String opportunityId, UUID tutor) throws Exception {
        return id(postJson("/api/v1/opportunities/" + opportunityId + "/offers", tutor, "{\"message\":\"Hello\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")));
    }

    private List<String> ids(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$[*].id");
    }

    private void forceOpportunityTime(String opportunityId, Instant createdAt) {
        jdbc.update(
                "UPDATE tutoring_opportunities SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(createdAt),
                UUID.fromString(opportunityId));
    }

    private void forceOfferTime(String offerId, Instant createdAt) {
        jdbc.update(
                "UPDATE tutor_offers SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(createdAt),
                UUID.fromString(offerId));
    }

    private void forceRelationshipTime(String relationshipId, Instant createdAt) {
        jdbc.update(
                "UPDATE learning_relationships SET created_at = ? WHERE id = ?",
                java.sql.Timestamp.from(createdAt),
                UUID.fromString(relationshipId));
    }

    @Test
    void allFourPagedCollectionsAreBoundedScopedStableAndDrainWithoutGaps() throws Exception {
        Instant tiedAt = Instant.parse("2026-01-01T00:00:00Z");

        // Mine opportunities: same timestamp exercises the UUID tie-break; another learner is excluded.
        String mineA = createOpportunity();
        String mineB = createOpportunity();
        String mineC = createOpportunity();
        forceOpportunityTime(mineA, tiedAt);
        forceOpportunityTime(mineB, tiedAt);
        forceOpportunityTime(mineC, tiedAt);
        UUID otherLearner = UUID.randomUUID();
        learners.add(otherLearner);
        String otherLearnerOpportunity =
                id(postJson("/api/v1/opportunities", otherLearner, """
                        {"subjectId":"%s","gradeId":"%s","title":"Other learner","description":"Scoped",
                         "teachingMode":"ONLINE","onlinePlatform":"Meet","feeAmount":10,
                         "feeUnit":"SESSION","timePreferences":[]}
                        """.formatted(UUID.randomUUID(), UUID.randomUUID()))
                        .andExpect(status().isCreated()));
        forceOpportunityTime(otherLearnerOpportunity, tiedAt);

        List<String> expectedMine = List.of(mineA, mineB, mineC).stream()
                .sorted(Comparator.reverseOrder())
                .toList();
        assertThat(ids(call(get("/api/v1/opportunities/mine?page=0&size=2"), learner)
                        .andExpect(status().isOk())))
                .containsExactlyElementsOf(expectedMine.subList(0, 2));
        assertThat(ids(call(get("/api/v1/opportunities/mine?page=1&size=2"), learner)
                        .andExpect(status().isOk())))
                .containsExactly(expectedMine.get(2));
        assertThat(ids(call(get("/api/v1/opportunities/mine?page=2&size=2"), learner)
                        .andExpect(status().isOk())))
                .isEmpty();
        call(get("/api/v1/opportunities/mine?size=51"), learner).andExpect(status().is(422));

        // Offers by opportunity: stable (createdAt,id) ordering and no leakage across parent requests.
        String scopedOpportunity = createOpportunity();
        String anotherOpportunity = createOpportunity();
        String byOpportunity1 = offer(scopedOpportunity, tutorA);
        String byOpportunity2 = offer(scopedOpportunity, tutorB);
        String byOpportunity3 = offer(scopedOpportunity, stranger);
        String unrelatedOffer = offer(anotherOpportunity, tutorA);
        for (String id : List.of(byOpportunity1, byOpportunity2, byOpportunity3, unrelatedOffer)) {
            forceOfferTime(id, tiedAt);
        }
        List<String> expectedOpportunityOffers = List.of(byOpportunity1, byOpportunity2, byOpportunity3).stream()
                .sorted()
                .toList();
        assertThat(ids(call(get("/api/v1/opportunities/%s/offers?page=0&size=2".formatted(scopedOpportunity)), learner)
                        .andExpect(status().isOk())))
                .containsExactlyElementsOf(expectedOpportunityOffers.subList(0, 2));
        assertThat(ids(call(get("/api/v1/opportunities/%s/offers?page=1&size=2".formatted(scopedOpportunity)), learner)
                        .andExpect(status().isOk())))
                .containsExactly(expectedOpportunityOffers.get(2));
        assertThat(ids(call(get("/api/v1/opportunities/%s/offers?page=2&size=2".formatted(scopedOpportunity)), learner)
                        .andExpect(status().isOk())))
                .isEmpty();

        // Tutor offers: multiple pages, stable descending tie-break, and a different tutor's offer excluded.
        UUID pagingTutor = UUID.randomUUID();
        String tutorOpportunity1 = createOpportunity();
        String tutorOpportunity2 = createOpportunity();
        String tutorOpportunity3 = createOpportunity();
        String tutorOffer1 = offer(tutorOpportunity1, pagingTutor);
        String tutorOffer2 = offer(tutorOpportunity2, pagingTutor);
        String tutorOffer3 = offer(tutorOpportunity3, pagingTutor);
        String otherTutorOffer = offer(tutorOpportunity3, tutorB);
        for (String id : List.of(tutorOffer1, tutorOffer2, tutorOffer3, otherTutorOffer)) forceOfferTime(id, tiedAt);
        List<String> expectedTutorOffers = List.of(tutorOffer1, tutorOffer2, tutorOffer3).stream()
                .sorted(Comparator.reverseOrder())
                .toList();
        assertThat(ids(call(get("/api/v1/offers/mine?page=0&size=2"), pagingTutor)
                        .andExpect(status().isOk())))
                .containsExactlyElementsOf(expectedTutorOffers.subList(0, 2));
        assertThat(ids(call(get("/api/v1/offers/mine?page=1&size=2"), pagingTutor)
                        .andExpect(status().isOk())))
                .containsExactly(expectedTutorOffers.get(2));
        assertThat(ids(call(get("/api/v1/offers/mine?page=2&size=2"), pagingTutor)
                        .andExpect(status().isOk())))
                .isEmpty();

        // Relationships are visible to either participant only; each participant drains the same stable set.
        List<String> relationships = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String opportunity = createOpportunity();
            String chosenOffer = offer(opportunity, tutorA);
            relationships.add(id(call(post("/api/v1/offers/%s/accept".formatted(chosenOffer)), learner)
                    .andExpect(status().isCreated())));
        }
        learners.add(stranger);
        String unrelatedOpportunity = createOpportunity(stranger);
        String unrelatedChosenOffer = offer(unrelatedOpportunity, tutorB);
        String unrelatedRelationship =
                id(call(post("/api/v1/offers/%s/accept".formatted(unrelatedChosenOffer)), stranger)
                        .andExpect(status().isCreated()));
        for (String id : relationships) forceRelationshipTime(id, tiedAt);
        forceRelationshipTime(unrelatedRelationship, tiedAt);
        List<String> expectedRelationships =
                relationships.stream().sorted(Comparator.reverseOrder()).toList();
        for (UUID participant : List.of(learner, tutorA)) {
            assertThat(ids(call(get("/api/v1/learning-relationships/mine?page=0&size=2"), participant)
                            .andExpect(status().isOk())))
                    .containsExactlyElementsOf(expectedRelationships.subList(0, 2));
            assertThat(ids(call(get("/api/v1/learning-relationships/mine?page=1&size=2"), participant)
                            .andExpect(status().isOk())))
                    .containsExactly(expectedRelationships.get(2));
            assertThat(ids(call(get("/api/v1/learning-relationships/mine?page=2&size=2"), participant)
                            .andExpect(status().isOk())))
                    .isEmpty();
        }
        assertThat(ids(call(get("/api/v1/learning-relationships/mine"), stranger)
                        .andExpect(status().isOk())))
                .containsExactly(unrelatedRelationship);
    }

    @Test
    void learnerCanSaveApplicantsOnlyForOwnRequestWithoutChangingOfferState() throws Exception {
        String opportunity = createOpportunity();
        String firstOffer = offer(opportunity, tutorA);
        String secondOffer = offer(opportunity, tutorB);
        String otherOpportunity = createOpportunity();
        String unrelatedOffer = offer(otherOpportunity, stranger);
        String savePath = "/api/v1/opportunities/" + opportunity + "/offers/" + firstOffer + "/save";

        call(put(savePath), learner).andExpect(status().isNoContent());
        Instant firstSavedAt = jdbc.queryForObject(
                "SELECT saved_at FROM learner_saved_offers WHERE learner_user_id = ? AND offer_id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(),
                learner,
                UUID.fromString(firstOffer));
        call(put(savePath), learner).andExpect(status().isNoContent());
        Instant repeatedSavedAt = jdbc.queryForObject(
                "SELECT saved_at FROM learner_saved_offers WHERE learner_user_id = ? AND offer_id = ?",
                (rs, row) -> rs.getTimestamp(1).toInstant(),
                learner,
                UUID.fromString(firstOffer));
        assertThat(repeatedSavedAt).isEqualTo(firstSavedAt);
        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].offerId").value(firstOffer))
                .andExpect(jsonPath("$[0].opportunityId").value(opportunity))
                .andExpect(jsonPath("$[0].tutorUserId").value(tutorA.toString()))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].savedAt").isNotEmpty())
                .andExpect(jsonPath("$[1]").doesNotExist());
        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers"), tutorA)
                .andExpect(status().isForbidden());

        UUID otherLearner = UUID.randomUUID();
        learners.add(otherLearner);
        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers"), otherLearner)
                .andExpect(status().isForbidden());
        call(put("/api/v1/opportunities/" + opportunity + "/offers/" + secondOffer + "/save"), otherLearner)
                .andExpect(status().isForbidden());
        call(put("/api/v1/opportunities/" + opportunity + "/offers/" + unrelatedOffer + "/save"), learner)
                .andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject(
                        "SELECT status FROM tutor_offers WHERE id = ?", String.class, UUID.fromString(firstOffer)))
                .isEqualTo("PENDING");
        call(delete(savePath), learner).andExpect(status().isNoContent());
        call(delete(savePath), learner).andExpect(status().isNoContent());
        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").doesNotExist());
        call(put("/api/v1/opportunities/" + opportunity + "/offers/" + UUID.randomUUID() + "/save"), learner)
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/opportunities/" + opportunity + "/saved-offers"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void savedApplicantsUseStableBoundedPagination() throws Exception {
        String opportunity = createOpportunity();
        Instant tiedAt = Instant.parse("2026-01-01T00:00:00Z");
        List<String> offerIds =
                List.of(offer(opportunity, tutorA), offer(opportunity, tutorB), offer(opportunity, stranger));
        for (String offerId : offerIds) {
            call(put("/api/v1/opportunities/" + opportunity + "/offers/" + offerId + "/save"), learner)
                    .andExpect(status().isNoContent());
            jdbc.update(
                    "UPDATE learner_saved_offers SET saved_at = ? WHERE learner_user_id = ? AND offer_id = ?",
                    java.sql.Timestamp.from(tiedAt),
                    learner,
                    UUID.fromString(offerId));
        }
        List<String> expected = jdbc.queryForList(
                "SELECT offer_id::text FROM learner_saved_offers WHERE learner_user_id = ? "
                        + "ORDER BY saved_at DESC, offer_id DESC",
                String.class,
                learner);

        assertThat(JsonPath.<List<String>>read(
                        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers?page=0&size=2"), learner)
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString(),
                        "$[*].offerId"))
                .containsExactlyElementsOf(expected.subList(0, 2));
        assertThat(JsonPath.<List<String>>read(
                        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers?page=1&size=2"), learner)
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString(),
                        "$[*].offerId"))
                .containsExactly(expected.get(2));
        call(get("/api/v1/opportunities/" + opportunity + "/saved-offers?size=51"), learner)
                .andExpect(status().is(422));
    }

    @Test
    void applicantPagesIncludeSavedStateOnlyForTheirPersistedOfferIds() throws Exception {
        String opportunity = createOpportunity();
        String firstOffer = offer(opportunity, tutorA);
        String secondOffer = offer(opportunity, tutorB);
        Instant tiedAt = Instant.parse("2026-01-01T00:00:00Z");
        forceOfferTime(firstOffer, tiedAt);
        forceOfferTime(secondOffer, tiedAt);
        List<String> expected = jdbc.queryForList(
                "SELECT id::text FROM tutor_offers WHERE opportunity_id = ? ORDER BY created_at, id",
                String.class,
                UUID.fromString(opportunity));
        String laterPageOffer = expected.get(1);
        call(put("/api/v1/opportunities/" + opportunity + "/offers/" + laterPageOffer + "/save"), learner)
                .andExpect(status().isNoContent());

        call(get("/api/v1/opportunities/" + opportunity + "/offers?page=0&size=1"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(expected.get(0)))
                .andExpect(jsonPath("$[0].savedByLearner").value(false));
        call(get("/api/v1/opportunities/" + opportunity + "/offers?page=1&size=1"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(laterPageOffer))
                .andExpect(jsonPath("$[0].savedByLearner").value(true));

        UUID otherLearner = UUID.randomUUID();
        learners.add(otherLearner);
        call(get("/api/v1/opportunities/" + opportunity + "/offers?page=1&size=1"), otherLearner)
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentDuplicateSubmissionsCreateOneOfferAndOneOutboxEvent() throws Exception {
        String opportunity = createOpportunity();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Callable<MvcResult> submit = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for concurrent submission start");
                }
                return postJson("/api/v1/opportunities/" + opportunity + "/offers", tutorA, "{\"message\":\"Hello\"}")
                        .andReturn();
            };
            Future<MvcResult> first = pool.submit(submit);
            Future<MvcResult> second = pool.submit(submit);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<MvcResult> responses = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertThat(responses)
                    .extracting(result -> result.getResponse().getStatus())
                    .containsExactlyInAnyOrder(201, 409);
            MvcResult duplicate = responses.stream()
                    .filter(result -> result.getResponse().getStatus() == 409)
                    .findFirst()
                    .orElseThrow();
            String duplicateCode = JsonPath.read(duplicate.getResponse().getContentAsString(), "$.code");
            assertThat(duplicateCode).isEqualTo("DUPLICATE");
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM tutor_offers WHERE opportunity_id = ? AND tutor_user_id = ?",
                            Integer.class,
                            UUID.fromString(opportunity),
                            tutorA))
                    .isEqualTo(1);
            assertThat(events(opportunity))
                    .filteredOn(event -> event.equals("marketplace.offer.created"))
                    .containsExactly("marketplace.offer.created");
        } finally {
            start.countDown();
            pool.shutdownNow();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void requestOfferAcceptFlow() throws Exception {
        String opportunity = createOpportunity();
        call(get("/api/v1/opportunities"), stranger)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(opportunity)).exists());

        String offerA = offer(opportunity, tutorA);
        String offerB = offer(opportunity, tutorB);
        postJson("/api/v1/opportunities/" + opportunity + "/offers", tutorA, "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE"));
        postJson("/api/v1/opportunities/" + opportunity + "/offers", learner, "{}")
                .andExpect(status().isForbidden());

        call(get("/api/v1/opportunities/" + opportunity + "/offers"), stranger).andExpect(status().isForbidden());
        call(get("/api/v1/opportunities/" + opportunity + "/offers"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
        String firstOffer = JsonPath.read(
                call(get("/api/v1/opportunities/" + opportunity + "/offers?page=0&size=1"), learner)
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$[0].id");
        String secondOffer = JsonPath.read(
                call(get("/api/v1/opportunities/" + opportunity + "/offers?page=1&size=1"), learner)
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.length()").value(1))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$[0].id");
        assertThat(List.of(firstOffer, secondOffer)).containsExactlyInAnyOrder(offerA, offerB);
        call(get("/api/v1/opportunities/" + opportunity + "/offers?page=2&size=1"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(get("/api/v1/opportunities/mine?page=1&size=1"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(post("/api/v1/offers/" + offerA + "/accept"), tutorA).andExpect(status().isForbidden());

        call(post("/api/v1/offers/" + offerA + "/accept"), learner)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.learnerUserId").value(learner.toString()))
                .andExpect(jsonPath("$.tutorUserId").value(tutorA.toString()))
                .andExpect(jsonPath("$.acceptedOfferId").value(offerA));

        call(get("/api/v1/opportunities/" + opportunity), stranger)
                .andExpect(jsonPath("$.status").value("CLOSED"));
        call(get("/api/v1/offers/mine"), tutorB)
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
        call(get("/api/v1/offers/mine?page=1&size=1"), tutorB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(get("/api/v1/learning-relationships/mine?page=1&size=1"), tutorA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(get("/api/v1/offers/mine?size=51"), tutorB).andExpect(status().is(422));
        call(post("/api/v1/offers/" + offerB + "/accept"), learner).andExpect(status().isConflict());
        postJson("/api/v1/opportunities/" + opportunity + "/offers", stranger, "{}")
                .andExpect(status().isConflict());
        call(get("/api/v1/learning-relationships/mine"), tutorA)
                .andExpect(jsonPath("$.length()").value(1));
        call(get("/api/v1/learning-relationships/mine"), learner)
                .andExpect(jsonPath("$.length()").value(1));

        String eligibility = "/internal/v1/chat-eligibility?userA=%s&userB=%s";
        call(get(eligibility.formatted(learner, tutorA)), tutorA)
                .andExpect(jsonPath("$.eligible").value(true));
        call(get(eligibility.formatted(learner, tutorB)), learner)
                .andExpect(jsonPath("$.eligible").value(false));
        call(get(eligibility.formatted(learner, tutorA)), stranger).andExpect(status().isForbidden());
        // Failed calls above (duplicate, forbidden, conflict) rolled back and left no events.
        assertThat(events(opportunity))
                .containsExactlyInAnyOrder(
                        "marketplace.offer.created",
                        "marketplace.offer.created",
                        "marketplace.offer.rejected:OTHER_OFFER_ACCEPTED",
                        "marketplace.offer.accepted");
        assertThat(timePreferenceRows(opportunity)).hasSize(1);
    }

    @Test
    void cancellingRejectsPendingOffersAndKeepsChatOpenOnlyWhileLive() throws Exception {
        String opportunity = createOpportunity();
        offer(opportunity, tutorA);
        String eligibility = "/internal/v1/chat-eligibility?userA=%s&userB=%s".formatted(learner, tutorA);
        call(get(eligibility), learner).andExpect(jsonPath("$.eligible").value(true));

        call(post("/api/v1/opportunities/" + opportunity + "/cancel"), tutorA).andExpect(status().isForbidden());
        call(post("/api/v1/opportunities/" + opportunity + "/cancel"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        call(get("/api/v1/offers/mine"), tutorA)
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
        call(get(eligibility), learner).andExpect(jsonPath("$.eligible").value(false));
        assertThat(events(opportunity))
                .containsExactlyInAnyOrder(
                        "marketplace.offer.created",
                        "marketplace.offer.rejected:REQUEST_CANCELLED",
                        "marketplace.opportunity.cancelled");
        assertThat(timePreferenceRows(opportunity)).hasSize(1);
    }

    @Test
    void learnerCanUpdateOwnOpenOpportunityButOthersAndClosedRequestsCannot() throws Exception {
        String opportunity = createOpportunity();
        String replacement = """
                {"subjectId":"%s","gradeId":"%s","title":"Updated title","description":"Updated requirements",
                 "teachingMode":"BOTH","sessionsPerWeek":3,"feeNegotiable":true}
                """.formatted(UUID.randomUUID(), UUID.randomUUID());

        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(replacement),
                        tutorA)
                .andExpect(status().isForbidden());
        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(replacement),
                        learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated title"))
                .andExpect(jsonPath("$.teachingMode").value("BOTH"));

        String offerId = offer(opportunity, tutorA);
        call(post("/api/v1/offers/" + offerId + "/accept"), learner).andExpect(status().isCreated());
        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(replacement),
                        learner)
                .andExpect(status().isConflict());
    }

    @Test
    void timePreferencesAreReconciledByNaturalKeyAndRepeatedSaveIsStable() throws Exception {
        String subjectId = UUID.randomUUID().toString();
        String gradeId = UUID.randomUUID().toString();
        String opportunity = createOpportunityWithTimes(subjectId, gradeId, """
                [{"dayOfWeek":"MONDAY","startTime":"18:00","endTime":"20:00"},
                 {"dayOfWeek":"TUESDAY","startTime":"18:00","endTime":"19:00"}]
                """);

        List<Map<String, Object>> initialRows = timePreferenceRows(opportunity);
        assertThat(initialRows).hasSize(2);
        Map<String, Object> initialMonday = rowForDay(initialRows, "MONDAY");

        String replacement = opportunityRequest(subjectId, gradeId, """
                [{"dayOfWeek":"MONDAY","startTime":"18:00","endTime":"20:00"},
                 {"dayOfWeek":"WEDNESDAY","startTime":"19:00","endTime":"20:00"}]
                """);
        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(replacement),
                        learner)
                .andExpect(status().isOk());

        List<Map<String, Object>> replacementRows = timePreferenceRows(opportunity);
        assertThat(replacementRows).hasSize(2);
        assertThat(replacementRows)
                .extracting(row -> row.get("day_of_week"))
                .containsExactlyInAnyOrder("MONDAY", "WEDNESDAY");
        Map<String, Object> replacementMonday = rowForDay(replacementRows, "MONDAY");
        assertThat(replacementMonday.get("id")).isEqualTo(initialMonday.get("id"));
        assertThat(replacementMonday.get("created_at")).isEqualTo(initialMonday.get("created_at"));

        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(replacement),
                        learner)
                .andExpect(status().isOk());
        List<Map<String, Object>> repeatedRows = timePreferenceRows(opportunity);
        assertThat(repeatedRows)
                .extracting(row -> row.get("id"))
                .containsExactlyInAnyOrderElementsOf(
                        replacementRows.stream().map(row -> row.get("id")).toList());
        assertThat(repeatedRows)
                .extracting(row -> row.get("created_at"))
                .containsExactlyInAnyOrderElementsOf(replacementRows.stream()
                        .map(row -> row.get("created_at"))
                        .toList());

        call(
                        put("/api/v1/opportunities/" + opportunity)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(opportunityRequest(subjectId, gradeId, "[]")),
                        learner)
                .andExpect(status().isOk());
        assertThat(timePreferenceRows(opportunity)).isEmpty();
    }

    @Test
    void rolesAreRequiredForBusinessCommands() throws Exception {
        UUID admin = UUID.randomUUID();
        when(jwtDecoder.decode(admin.toString()))
                .thenReturn(Jwt.withTokenValue(admin.toString())
                        .header("alg", "none")
                        .subject(admin.toString())
                        .claim("roles", List.of("ADMIN"))
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(600))
                        .build());

        postJson("/api/v1/opportunities", admin, "{}").andExpect(status().isForbidden());
        postJson("/api/v1/opportunities/" + UUID.randomUUID() + "/offers", admin, "{}")
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidInputAndMissingTokenAreRejected() throws Exception {
        postJson("/api/v1/opportunities", learner, "{\"title\":\"x\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        call(get("/api/v1/opportunities/" + UUID.randomUUID()), learner).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/opportunities")).andExpect(status().isUnauthorized());
    }

    @Test
    void concurrentAcceptsLetExactlyOneOfferWin() throws Exception {
        String opportunity = createOpportunity();
        List<UUID> offers = List.of(
                UUID.fromString(offer(opportunity, tutorA)),
                UUID.fromString(offer(opportunity, tutorB)),
                UUID.fromString(offer(opportunity, stranger)));

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(offers.size());
        List<Future<String>> results = new ArrayList<>();
        for (UUID offerId : offers) {
            Callable<String> accept = () -> {
                start.await();
                try {
                    offerService.accept(learner, offerId);
                    return "ACCEPTED";
                } catch (DomainException e) {
                    return e.code();
                }
            };
            results.add(pool.submit(accept));
        }
        start.countDown();
        List<String> outcomes = new ArrayList<>();
        for (Future<String> result : results) outcomes.add(result.get());
        pool.shutdown();

        assertThat(outcomes).containsOnlyOnce("ACCEPTED");
        assertThat(outcomes).filteredOn(o -> !o.equals("ACCEPTED")).containsOnly("INVALID_STATE");
        call(get("/api/v1/learning-relationships/mine"), learner)
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(events(opportunity)).containsOnlyOnce("marketplace.offer.accepted");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tutor_offers WHERE opportunity_id = ? AND status = 'ACCEPTED'",
                        Integer.class,
                        UUID.fromString(opportunity)))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM learning_relationships r "
                                + "JOIN tutor_offers o ON o.id = r.accepted_offer_id WHERE o.opportunity_id = ?",
                        Integer.class,
                        UUID.fromString(opportunity)))
                .isEqualTo(1);
        assertThat(timePreferenceRows(opportunity)).hasSize(1);
    }

    private String createOpportunityWithTimes(String subjectId, String gradeId, String timePreferences)
            throws Exception {
        return id(postJson("/api/v1/opportunities", learner, opportunityRequest(subjectId, gradeId, timePreferences))
                .andExpect(status().isCreated()));
    }

    private String opportunityRequest(String subjectId, String gradeId, String timePreferences) {
        return """
                {"subjectId":"%s","gradeId":"%s","title":"Grade 10 maths","description":"Algebra help",
                 "teachingMode":"ONLINE","onlinePlatform":"Google Meet","feeAmount":150000.00,
                 "feeUnit":"SESSION","timePreferences":%s}
                """.formatted(subjectId, gradeId, timePreferences);
    }

    private List<Map<String, Object>> timePreferenceRows(String opportunityId) {
        return jdbc.queryForList(
                "SELECT id, day_of_week, start_time, end_time, created_at "
                        + "FROM tutoring_opportunity_time_preferences WHERE opportunity_id = ? "
                        + "ORDER BY day_of_week, start_time, end_time",
                UUID.fromString(opportunityId));
    }

    private Map<String, Object> rowForDay(List<Map<String, Object>> rows, String dayOfWeek) {
        return rows.stream()
                .filter(row -> dayOfWeek.equals(row.get("day_of_week")))
                .findFirst()
                .orElseThrow();
    }
}
