package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.tutornet.marketplace.application.port.in.OfferServicePort;
import com.tutornet.marketplace.domain.DomainException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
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

    private MockMvc mvc;
    private final UUID learner = UUID.randomUUID();
    private final UUID tutorA = UUID.randomUUID();
    private final UUID tutorB = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none")
                .subject(call.getArgument(0))
                .claim("roles", List.of(call.getArgument(0).equals(learner.toString()) ? "LEARNER" : "TUTOR"))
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
        return id(postJson("/api/v1/opportunities", learner, """
                        {"subjectId":"%s","gradeId":"%s","title":"Grade 10 maths","description":"Algebra help",
                         "teachingMode":"ONLINE","onlinePlatform":"Google Meet","feeAmount":150000.00,
                         "feeUnit":"SESSION","timePreferences":[
                           {"dayOfWeek":"MONDAY","startTime":"18:00","endTime":"20:00"}]}
                        """.formatted(UUID.randomUUID(), UUID.randomUUID()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.learnerUserId").value(learner.toString()))
                .andExpect(jsonPath("$.timePreferences[0].startTime").value("18:00:00")));
    }

    private String offer(String opportunityId, UUID tutor) throws Exception {
        return id(postJson("/api/v1/opportunities/" + opportunityId + "/offers", tutor, "{\"message\":\"Hello\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")));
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
        call(post("/api/v1/offers/" + offerA + "/accept"), tutorA).andExpect(status().isForbidden());

        call(post("/api/v1/offers/" + offerA + "/accept"), learner)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.learnerUserId").value(learner.toString()))
                .andExpect(jsonPath("$.tutorUserId").value(tutorA.toString()))
                .andExpect(jsonPath("$.acceptedOfferId").value(offerA))
                .andExpect(jsonPath("$.opportunityId").value(opportunity));

        call(get("/api/v1/opportunities/" + opportunity), stranger)
                .andExpect(jsonPath("$.status").value("CLOSED"));
        call(get("/api/v1/offers/mine"), tutorB)
                .andExpect(jsonPath("$[0].status").value("REJECTED"));
        call(post("/api/v1/offers/" + offerB + "/accept"), learner).andExpect(status().isConflict());
        postJson("/api/v1/opportunities/" + opportunity + "/offers", stranger, "{}")
                .andExpect(status().isConflict());
        // tutorA already applied, but the request is closed: the state is reported, not the duplicate
        postJson("/api/v1/opportunities/" + opportunity + "/offers", tutorA, "{}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE"));
        call(get("/api/v1/learning-relationships/mine"), tutorA)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].opportunityId").value(opportunity));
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
                        "marketplace.opportunity.created",
                        "marketplace.offer.created",
                        "marketplace.offer.created",
                        "marketplace.offer.rejected:OTHER_OFFER_ACCEPTED",
                        "marketplace.offer.accepted");
        assertThat(timePreferenceRows(opportunity)).hasSize(1);
    }

    @Test
    void openListFiltersBySubjectAndGrade() throws Exception {
        String first = createOpportunity();
        String second = createOpportunity();
        String body = call(get("/api/v1/opportunities/" + first), stranger)
                .andReturn()
                .getResponse()
                .getContentAsString();
        String subjectId = JsonPath.read(body, "$.subjectId");
        String gradeId = JsonPath.read(body, "$.gradeId");
        String filtered = "/api/v1/opportunities?subjectId=%s&gradeId=%s";

        call(get("/api/v1/opportunities?subjectId=" + subjectId), stranger)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(header().string("X-Total-Count", "1"))
                .andExpect(header().string("X-Has-Next", "false"));
        // at least two open requests exist, so a one-item page has a next page
        call(get("/api/v1/opportunities?size=1"), stranger)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(header().string("X-Has-Next", "true"));
        call(get(filtered.formatted(subjectId, gradeId)), stranger)
                .andExpect(jsonPath("$.length()").value(1));
        call(get(filtered.formatted(subjectId, UUID.randomUUID())), stranger)
                .andExpect(jsonPath("$.length()").value(0));
        call(get("/api/v1/opportunities?size=50"), stranger)
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(second)).exists());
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
                        "marketplace.opportunity.created",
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
    void offlineRequestStoredWithoutProvinceStillLoadsButMustBeFixedOnEdit() throws Exception {
        // Written before "OFFLINE needs a province" existed.
        UUID legacy = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO tutoring_opportunities (id, learner_user_id, subject_id, grade_id, title, teaching_mode,"
                        + " status, created_at, updated_at) VALUES (?, ?, ?, ?, 'Old offline request', 'OFFLINE',"
                        + " 'OPEN', now(), now())",
                legacy,
                learner,
                UUID.randomUUID(),
                UUID.randomUUID());

        call(get("/api/v1/opportunities/mine"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].teachingMode".formatted(legacy))
                        .value("OFFLINE"));
        call(get("/api/v1/opportunities/" + legacy), learner).andExpect(status().isOk());
        call(get("/api/v1/opportunities/" + legacy + "/offers"), learner).andExpect(status().isOk());

        call(
                        put("/api/v1/opportunities/" + legacy)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"subjectId":"%s","gradeId":"%s","title":"Old offline request",
                                         "teachingMode":"OFFLINE"}
                                        """.formatted(UUID.randomUUID(), UUID.randomUUID())),
                        learner)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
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
