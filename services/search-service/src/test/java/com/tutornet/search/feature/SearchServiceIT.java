package com.tutornet.search.feature;

import static com.tutornet.search.support.SearchFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.in.messaging.SkillNotificationConsumer;
import com.tutornet.search.adapter.out.http.HttpProjectionSnapshots;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.in.*;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.application.usecase.ProjectionUseCase;
import com.tutornet.search.domain.*;
import com.tutornet.search.support.*;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** Real Search HTTP, Kafka, Elasticsearch and PostgreSQL; only owner HTTP APIs are simulated. */
@Testcontainers
@DirtiesContext
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "search.enabled=true",
            "search.worker-enabled=false",
            "platform.messaging.kafka.enabled=true",
            "search.audience=tutornet-api",
            "search.operator-client-ids=search-operator",
            "platform.http-client.read-timeout=2s",
            "logging.level.org.apache.kafka=WARN"
        })
class SearchServiceIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final GenericContainer<?> ELASTIC = new GenericContainer<>(
                    "docker.elastic.co/elasticsearch/elasticsearch:9.1.5")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
            .withExposedPorts(9200)
            // Root HTTP readiness can precede index-create readiness; wait for a yellow cluster instead.
            .waitingFor(Wait.forHttp("/_cluster/health?wait_for_status=yellow&timeout=90s")
                    .forStatusCode(200)
                    .withStartupTimeout(Duration.ofMinutes(2)));

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    static final SearchSimulation SIM = new SearchSimulation();
    static final SearchTestIssuer ISSUER = new SearchTestIssuer();
    static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        p.add("spring.datasource.username", POSTGRES::getUsername);
        p.add("spring.datasource.password", POSTGRES::getPassword);
        p.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        // The Testcontainers broker is plaintext; application.yml defaults to SASL_SSL for AWS.
        p.add("spring.kafka.properties.security.protocol", () -> "PLAINTEXT");
        p.add("search.elasticsearch-url", SearchServiceIT::elasticUrl);
        p.add("search.issuer", () -> ISSUER.url);
        p.add("search.jwk-set-uri", () -> ISSUER.url + "/jwks");
        for (var source : ProjectionSource.values())
            p.add("search.sources." + source.name().toLowerCase(Locale.ROOT) + ".base-url", () -> sourceUrl(source));
    }

    static String elasticUrl() {
        return "http://" + ELASTIC.getHost() + ":" + ELASTIC.getMappedPort(9200);
    }

    static String sourceUrl(ProjectionSource source) {
        return SIM.url + "/" + source.name().toLowerCase(Locale.ROOT);
    }

    @AfterAll
    static void closeSources() {
        SIM.close();
        ISSUER.close();
    }

    @Autowired
    ObjectMapper json;

    @Autowired
    ProjectionOperations projections;

    @Autowired
    RebuildOperations rebuilds;

    @Autowired
    RebuildStore jobs;

    @Autowired
    SearchIndex index;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    KafkaTemplate<Object, Object> kafka;

    @Autowired
    RestClient platformRestClient;

    @LocalServerPort
    int port;

    String learner, tutor, operator;

    @BeforeEach
    void reset() throws Exception {
        jdbc.update("DELETE FROM search_index_rebuilds");
        for (var type : IndexType.values()) {
            index.refreshAndCount(type.alias());
            var response = request(
                    "POST",
                    elasticUrl() + "/" + type.alias() + "/_delete_by_query?refresh=true",
                    null,
                    Map.of("query", Map.of("match_all", Map.of())));
            assertThat(response.statusCode()).isEqualTo(200);
        }
        for (var source : ProjectionSource.values()) resetSource(source, Map.of("items", List.of()));
        learner = ISSUER.token(List.of("LEARNER"), null, null, "tutornet-api", false);
        tutor = ISSUER.token(List.of("TUTOR"), null, null, "tutornet-api", false);
        operator = ISSUER.token(List.of(), "search-operator", "search.rebuild", "tutornet-api", false);
    }

    @Test
    void filtersAreConjoinedAndMatchWithinTheSameCapabilityRateAndWindow() throws Exception {
        seed();
        String all = "?subjectId=" + MATH + "&gradeId=" + GRADE10 + "&areaId=" + AREA + "&mode=ONLINE"
                + "&minPrice=90000&maxPrice=110000&currency=VND&billingUnit=HOUR"
                + "&availableFrom=2030-01-01T09:30:00Z&availableTo=2030-01-01T10:30:00Z&minRating=4";
        assertCount("tutors" + all, 1);
        assertCount("tutors?subjectId=" + MATH + "&gradeId=" + GRADE12, 0);
        assertCount("tutors?maxPrice=60000&currency=VND&billingUnit=HOUR", 0);
        assertCount("tutors?maxPrice=60000&currency=VND&billingUnit=SESSION", 1);
        assertCount("tutors?currency=USD&billingUnit=HOUR", 0);
        assertCount("tutors?availableFrom=2030-01-01T10:30:00Z&availableTo=2030-01-02T14:00:00Z", 0);
        assertCount("tutors?areaId=" + id(99), 0);
        assertCount("tutors?subjectId=" + id(99) + "&subjectId=" + MATH, 1);
        var body = body(api("GET", "/api/v1/search/tutors", learner, null));
        assertThat(body.toString()).doesNotContain("revision", "visible", "email", "password");
    }

    @Test
    void validatesBoundsUnknownParametersAndUnsupportedSorts() throws Exception {
        for (String query : List.of(
                "?page=-1",
                "?size=101",
                "?page=100&size=100",
                "?minPrice=2",
                "?currency=VND",
                "?mode=BOTH",
                "?minRating=0",
                "?minRating=6",
                "?subjectId=invalid",
                "?availableFrom=2030-01-01T10:00:00Z",
                "?minPrice=2&maxPrice=1&currency=VND&billingUnit=HOUR",
                "?size=1&size=2",
                "?q=math",
                "?sort=newest",
                "?sort=anything",
                "?page=")) {
            var response = api("GET", "/api/v1/search/tutors" + query, learner, null);
            assertThat(response.statusCode()).as(query).isEqualTo(400);
            assertThat(body(response).path("status").asInt()).isEqualTo(400);
        }
        assertThat(api("GET", "/api/v1/search/opportunities?minRating=4", tutor, null)
                        .statusCode())
                .isEqualTo(400);
        assertThat(api("GET", "/api/v1/search/opportunities?sort=price_asc&currency=VND&billingUnit=HOUR", tutor, null)
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void unratedSortsPaginationAndEmptyResultsHaveStableSemantics() throws Exception {
        seed();
        projections.apply(new ProjectionChange(
                SECOND,
                ProjectionSource.PROFILE,
                1,
                new ProjectionData.Profile(
                        true,
                        "Second tutor",
                        null,
                        List.of(AREA),
                        List.of("ONLINE"),
                        List.of(new ProjectionData.Rate(BigDecimal.valueOf(80000), "VND", "HOUR")))));
        projections.apply(
                new ProjectionChange(SECOND, ProjectionSource.REPUTATION, 1, new ProjectionData.Reputation(null, 0)));
        refresh();
        assertCount("tutors", 2);
        assertCount("tutors?minRating=1", 1);
        var first = body(
                api("GET", "/api/v1/search/tutors?sort=price_asc&currency=VND&billingUnit=HOUR&size=1", learner, null));
        assertThat(first.path("hasNext").asBoolean()).isTrue();
        assertThat(first.path("items").get(0).path("id").asText()).isEqualTo(SECOND.toString());
        var second = body(api(
                "GET",
                "/api/v1/search/tutors?sort=price_asc&currency=VND&billingUnit=HOUR&size=1&page=1",
                learner,
                null));
        assertThat(second.path("hasNext").asBoolean()).isFalse();
        assertThat(second.path("items").get(0).path("id").asText()).isEqualTo(TUTOR.toString());
        assertCount("tutors?page=5", 0);
        var descending =
                body(api("GET", "/api/v1/search/tutors?sort=price_desc&currency=VND&billingUnit=HOUR", learner, null));
        assertThat(descending.path("items").get(0).path("id").asText()).isEqualTo(TUTOR.toString());
        assertCount("tutors?sort=rating_desc", 2);
    }

    @Test
    void authorizationValidatesRolesAudienceExpiryAndOperatorClientScope() throws Exception {
        assertThat(api("GET", "/api/v1/search/tutors", null, null).statusCode()).isEqualTo(401);
        assertThat(api("GET", "/api/v1/search/tutors", tutor, null).statusCode())
                .isEqualTo(403);
        assertThat(api("GET", "/api/v1/search/opportunities", learner, null).statusCode())
                .isEqualTo(403);
        for (String invalid : List.of(
                ISSUER.token(List.of("LEARNER"), null, null, "wrong", false),
                ISSUER.token(List.of("LEARNER"), null, null, "tutornet-api", true),
                "malformed"))
            assertThat(api("GET", "/api/v1/search/tutors", invalid, null).statusCode())
                    .isEqualTo(401);
        for (String denied : List.of(
                learner,
                ISSUER.token(List.of(), "other-client", "search.rebuild", "tutornet-api", false),
                ISSUER.token(List.of(), "search-operator", "search.read", "tutornet-api", false)))
            assertThat(api("POST", "/internal/v1/search/index-rebuilds", denied, Map.of("indexType", "TUTORS"))
                            .statusCode())
                    .isEqualTo(403);
        var started = api("POST", "/internal/v1/search/index-rebuilds", operator, Map.of("indexType", "TUTORS"));
        assertThat(started.statusCode()).isEqualTo(202);
        String location = started.headers().firstValue("Location").orElseThrow();
        assertThat(api("GET", location, operator, null).statusCode()).isEqualTo(200);
        assertThat(api("POST", "/internal/v1/search/index-rebuilds", operator, Map.of("indexType", "TUTORS"))
                        .statusCode())
                .isEqualTo(409);
        assertThat(body(api("GET", "/internal/v1/search/index-rebuilds?indexType=TUTORS&status=QUEUED", operator, null))
                        .size())
                .isEqualTo(1);
        assertThat(api("GET", "/internal/v1/search/index-rebuilds/" + UUID.randomUUID(), operator, null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(api("POST", "/internal/v1/search/index-rebuilds", operator, Map.of())
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void identityAccessTokenTypeIsAcceptedWithoutBypassingAudienceExpiryOrRoles() throws Exception {
        seed();
        var access = ISSUER.token(List.of("LEARNER"), null, null, "tutornet-api", false, "at+jwt");
        assertThat(api("GET", "/api/v1/search/tutors", access, null).statusCode())
                .isEqualTo(200);
        for (String invalid : List.of(
                ISSUER.token(List.of("LEARNER"), null, null, "wrong", false, "at+jwt"),
                ISSUER.token(List.of("LEARNER"), null, null, "tutornet-api", true, "at+jwt"),
                ISSUER.token(List.of("LEARNER"), null, null, "tutornet-api", false, "refresh+jwt"))) {
            assertThat(api("GET", "/api/v1/search/tutors", invalid, null).statusCode())
                    .isEqualTo(401);
        }
        var wrongRole = ISSUER.token(List.of("TUTOR"), null, null, "tutornet-api", false, "at+jwt");
        assertThat(api("GET", "/api/v1/search/tutors", wrongRole, null).statusCode())
                .isEqualTo(403);
    }

    @Test
    void kafkaHandlesDuplicatesOutOfOrderUpdatesAndPrivacyTombstones() throws Exception {
        for (var change : changes()) publish(change);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            refresh();
            assertCount("tutors", 1);
            assertCount("opportunities", 1);
        });
        var hidden = new ProjectionChange(
                TUTOR, ProjectionSource.PROFILE, 3, new ProjectionData.Profile(false, null, null, null, null, null));
        publish(hidden);
        publish(hidden);
        publish(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 2, profile()));
        publish(new ProjectionChange(TUTOR, ProjectionSource.SKILLS, 8, skills()));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            var doc = body(request("GET", elasticUrl() + "/tutors-read/_doc/" + TUTOR, null, null));
            assertThat(doc.path("_source").path("skills").path("revision").asInt())
                    .isEqualTo(8);
            assertThat(doc.path("_source").path("profile").path("revision").asInt())
                    .isEqualTo(3);
            refresh();
            assertCount("tutors", 0);
        });
        projections.apply(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 4, profile()));
        refresh();
        assertCount("tutors", 1);
    }

    @Test
    void poisonEventsReachDltAndDoNotBlockLaterValidRecords() throws Exception {
        String topic = ProjectionSource.PROFILE.topic();
        var properties = new Properties();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, "search-dlt-test-" + UUID.randomUUID());
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer =
                new KafkaConsumer<String, String>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic + ".DLT"));
            kafka.send(topic, TUTOR.toString(), "{invalid-json").get(10, TimeUnit.SECONDS);
            publish(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 1, profile()));
            await().atMost(Duration.ofSeconds(30))
                    .until(() -> !consumer.poll(Duration.ofMillis(500)).isEmpty());
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                refresh();
                assertCount("tutors", 1);
            });
        }
    }

    @Test
    void replayedOwnerSnapshotCannotReopenANewerClosedOpportunity() throws Exception {
        UUID id = UUID.randomUUID();
        var open = new ProjectionData.Opportunity(
                "OPEN", "Replay", MATH, null, List.of(), List.of("ONLINE"), null, List.of(), Instant.now(), null);
        var closed = new ProjectionData.Opportunity("CLOSED", null, null, null, null, null, null, null, null, null);
        String alias = IndexType.OPPORTUNITIES.alias();
        index.replaceOrdered(alias, id, ProjectionSource.OPPORTUNITY, 100, open);
        index.replaceOrdered(alias, id, ProjectionSource.OPPORTUNITY, 200, closed);
        // A DLT replay of the older OPEN snapshot arrives last.
        index.replaceOrdered(alias, id, ProjectionSource.OPPORTUNITY, 100, open);
        var doc = body(request("GET", elasticUrl() + "/" + alias + "/_doc/" + id, null, null));
        assertThat(doc.path("_source").path("opportunity").path("status").asText())
                .isEqualTo("CLOSED");
        assertThat(doc.path("_source").path("opportunity").path("revision").asLong())
                .isEqualTo(200);
    }

    @Test
    void opportunityLifecycleAndExpiryDoNotLeakClosedListings() throws Exception {
        seed();
        assertCount(
                "opportunities?subjectId=" + MATH + "&gradeId=" + GRADE10
                        + "&minPrice=100000&currency=VND&billingUnit=HOUR&sort=newest",
                1);
        assertCount("opportunities?availableFrom=2030-01-01T09:30:00Z&availableTo=2030-01-01T10:30:00Z", 1);
        for (String status : List.of("CLOSED", "DELETED", "EXPIRED")) {
            projections.apply(new ProjectionChange(
                    OPPORTUNITY,
                    ProjectionSource.OPPORTUNITY,
                    2 + List.of("CLOSED", "DELETED", "EXPIRED").indexOf(status),
                    opportunity(status)));
            projections.apply(new ProjectionChange(OPPORTUNITY, ProjectionSource.OPPORTUNITY, 1, opportunity("OPEN")));
            refresh();
            assertCount("opportunities", 0);
        }
        var base = opportunity("OPEN");
        projections.apply(new ProjectionChange(
                SECOND,
                ProjectionSource.OPPORTUNITY,
                1,
                new ProjectionData.Opportunity(
                        "OPEN",
                        base.title(),
                        MATH,
                        GRADE10,
                        base.areaIds(),
                        base.modes(),
                        base.budget(),
                        List.of(),
                        Instant.parse("2000-01-01T00:00:00Z"),
                        Instant.parse("2001-01-01T00:00:00Z"))));
        refresh();
        assertCount("opportunities", 0);
    }

    @Test
    void rebuildReadsEveryOwnerPaginatesAndAtomicallySwitchesAlias() throws Exception {
        exportFixtures();
        var second = new ProjectionChange(SECOND, ProjectionSource.PROFILE, 1, profile());
        resetSource(
                ProjectionSource.PROFILE,
                Map.of("items", List.of(payload(changes().getFirst()), payload(second)), "pageSize", 1));
        for (var type : IndexType.values()) {
            var job = rebuilds.start(type);
            String old = index.current(type);
            assertThat(old).isEqualTo(job.sourceIndex());
            assertThat(index.current(type)).isNotEqualTo(job.targetIndex());
            rebuilds.runPending();
            var finished = rebuilds.get(job.id());
            assertThat(finished.status()).isEqualTo(RebuildJob.Status.SUCCEEDED);
            assertThat(finished.processedDocuments()).isEqualTo(type == IndexType.TUTORS ? 2 : 1);
            assertThat(finished.failedDocuments()).isZero();
            assertThat(finished.startedAt()).isNotNull();
            assertThat(finished.completedAt()).isNotNull();
            assertThat(index.current(type)).isEqualTo(job.targetIndex());
        }
        assertCount("tutors", 2);
        assertCount("opportunities", 1);
        assertThat(requestCount(ProjectionSource.PROFILE)).isEqualTo(2);
        for (var source : List.of(
                ProjectionSource.SKILLS,
                ProjectionSource.AVAILABILITY,
                ProjectionSource.REPUTATION,
                ProjectionSource.OPPORTUNITY)) assertThat(requestCount(source)).isEqualTo(1);
    }

    @Test
    void liveNewerEventWinsWhileOlderSnapshotIsBeingRebuilt() throws Exception {
        seed();
        exportFixtures();
        resetSource(
                ProjectionSource.PROFILE,
                Map.of("items", List.of(payload(changes().getFirst())), "delayMs", 700));
        var job = rebuilds.start(IndexType.TUTORS);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var worker = executor.submit(rebuilds::runPending);
            await().atMost(Duration.ofSeconds(10)).until(() -> requestCount(ProjectionSource.PROFILE) > 0);
            projections.apply(new ProjectionChange(
                    TUTOR,
                    ProjectionSource.PROFILE,
                    5,
                    new ProjectionData.Profile(false, null, null, null, null, null)));
            worker.get(15, TimeUnit.SECONDS);
        }
        assertThat(rebuilds.get(job.id()).status()).isEqualTo(RebuildJob.Status.SUCCEEDED);
        assertCount("tutors", 0);
        var doc = body(request("GET", elasticUrl() + "/tutors-read/_doc/" + TUTOR, null, null));
        assertThat(doc.path("_source").path("profile").path("revision").asInt()).isEqualTo(5);
    }

    @Test
    void upstreamErrorsTimeoutsAndBrokenPaginationFailRebuildWithoutChangingAlias() throws Exception {
        seed();
        for (var fault : List.of(
                Map.of("errorStatus", 503),
                Map.of("errorStatus", 502, "html", true),
                Map.of("delayMs", 2500),
                Map.of("cursorLoop", true))) {
            resetSource(ProjectionSource.OPPORTUNITY, fault);
            String old = index.current(IndexType.OPPORTUNITIES);
            var job = rebuilds.start(IndexType.OPPORTUNITIES);
            rebuilds.runPending();
            var failed = rebuilds.get(job.id());
            assertThat(failed.status()).as(fault.toString()).isEqualTo(RebuildJob.Status.FAILED);
            assertThat(failed.errorMessage()).isNotBlank();
            assertThat(failed.errorMessage()).doesNotContain("Bearer", "<h1>", "http:");
            assertThat(index.current(IndexType.OPPORTUNITIES)).isEqualTo(old);
            assertCount("opportunities", 1);
        }
    }

    @Test
    void restartReconcilesInterruptedRebuildAndCompletedAliasSwap() {
        var interrupted = rebuilds.start(IndexType.TUTORS);
        index.create(IndexType.TUTORS, interrupted.targetIndex());
        jobs.transition(interrupted.id(), RebuildJob.Status.RUNNING, 0, 0, null);
        rebuilds.runPending();
        assertThat(rebuilds.get(interrupted.id()).status()).isEqualTo(RebuildJob.Status.FAILED);
        var swapped = rebuilds.start(IndexType.TUTORS);
        index.create(IndexType.TUTORS, swapped.targetIndex());
        jobs.transition(swapped.id(), RebuildJob.Status.RUNNING, 0, 0, null);
        jobs.transition(swapped.id(), RebuildJob.Status.VERIFYING, 0, 0, null);
        jobs.transition(swapped.id(), RebuildJob.Status.SWITCHING, 0, 0, null);
        index.switchAlias(IndexType.TUTORS, swapped.sourceIndex(), swapped.targetIndex());
        rebuilds.runPending();
        assertThat(rebuilds.get(swapped.id()).status()).isEqualTo(RebuildJob.Status.SUCCEEDED);
    }

    @Test
    void concurrentRebuildCreationAndWorkersAreExclusivePerType() throws Exception {
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var successes = new AtomicInteger();
            var conflicts = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++)
                futures.add(executor.submit(() -> {
                    try {
                        rebuilds.start(IndexType.TUTORS);
                        successes.incrementAndGet();
                    } catch (SearchFailure e) {
                        assertThat(e.status()).isEqualTo(409);
                        conflicts.incrementAndGet();
                    }
                }));
            for (var future : futures) future.get(15, TimeUnit.SECONDS);
            assertThat(successes.get()).isEqualTo(1);
            assertThat(conflicts.get()).isEqualTo(7);
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var calls = new AtomicInteger();
            var first = executor.submit(() -> jobs.runOne(IndexType.TUTORS, job -> {
                calls.incrementAndGet();
                entered.countDown();
                try {
                    assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            }));
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            try {
                jobs.runOne(IndexType.TUTORS, job -> calls.incrementAndGet());
            } finally {
                release.countDown();
            }
            first.get(5, TimeUnit.SECONDS);
            assertThat(calls.get()).isEqualTo(1);
        }
    }

    @Test
    void queriesDoNotCallOwnersAndSupportFiftyConcurrentRequests() throws Exception {
        seed();
        for (var source : ProjectionSource.values()) resetSource(source, Map.of("errorStatus", 503));
        var latencies = new ArrayList<Long>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Long>> calls = new ArrayList<>();
            for (int i = 0; i < 50; i++)
                calls.add(executor.submit(() -> {
                    long start = System.nanoTime();
                    assertCount("tutors?subjectId=" + MATH, 1);
                    return (System.nanoTime() - start) / 1_000_000;
                }));
            for (var call : calls) latencies.add(call.get(30, TimeUnit.SECONDS));
        }
        for (var source : ProjectionSource.values())
            assertThat(requestCount(source)).isZero();
        Collections.sort(latencies);
        java.nio.file.Files.writeString(
                java.nio.file.Path.of("target/search-load-result.txt"),
                "requests=50 errors=0 p50_ms=" + latencies.get(24) + " p95_ms=" + latencies.get(47) + " max_ms="
                        + latencies.getLast() + "\n");
    }

    @Test
    void exactOperationalSchemaAndOptionalCapabilitiesRemainIsolated() {
        assertThat(jdbc.queryForList(
                        "SELECT column_name FROM information_schema.columns WHERE table_name='search_index_rebuilds' ORDER BY ordinal_position",
                        String.class))
                .containsExactly(
                        "id",
                        "index_type",
                        "source_index",
                        "target_index",
                        "status",
                        "processed_documents",
                        "failed_documents",
                        "started_at",
                        "completed_at",
                        "error_message",
                        "created_at",
                        "updated_at");
        var tables = jdbc.queryForList("SELECT tablename FROM pg_tables WHERE schemaname='public'", String.class);
        assertThat(tables)
                .doesNotContain(
                        "platform_outbox_event",
                        "platform_inbox_event",
                        "platform_idempotency_record",
                        "profiles",
                        "users");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM pg_indexes WHERE tablename='search_index_rebuilds'", Integer.class))
                .isEqualTo(5);
    }

    @Test
    void legacyProfileAdapterUsesActualPublicContractAndNeverRetainsHiddenFields() throws Exception {
        var adapter = new HttpProjectionSnapshots(
                platformRestClient,
                json,
                new ProjectionCodec(json),
                Map.of(),
                new HttpProjectionSnapshots.Endpoint(sourceUrl(ProjectionSource.PROFILE), "test-only-token"),
                null);
        resetSource(
                ProjectionSource.PROFILE,
                Map.of(
                        "profile",
                        Map.of(
                                "userId",
                                TUTOR,
                                "tutorPublic",
                                true,
                                "tutor",
                                Map.of(
                                        "userId",
                                        TUTOR,
                                        "fullName",
                                        "Public name",
                                        "bio",
                                        "public bio",
                                        "email",
                                        "private@example.test",
                                        "tutor",
                                        Map.of(
                                                "teachingMode",
                                                "BOTH",
                                                "currency",
                                                "VND",
                                                "teachingAreas",
                                                List.of(Map.of("id", AREA)),
                                                "rates",
                                                List.of(Map.of("amount", 100000, "billingUnit", "HOUR")))))));
        var profile = adapter.profile(TUTOR);
        assertThat(profile.modes()).containsExactly("ONLINE", "OFFLINE");
        assertThat(json.writeValueAsString(profile)).doesNotContain("private@example.test");
        resetSource(
                ProjectionSource.PROFILE,
                Map.of(
                        "profile",
                        Map.of("userId", TUTOR, "tutorPublic", false, "tutor", Map.of("fullName", "Private"))));
        assertThat(adapter.profile(TUTOR).fullName()).isNull();
        resetSource(ProjectionSource.PROFILE, Map.of("profile", Map.of("userId", SECOND, "tutorPublic", false)));
        assertThatThrownBy(() -> adapter.profile(TUTOR)).isInstanceOf(SearchFailure.class);
    }

    private HttpProjectionSnapshots skillAdapter() {
        return new HttpProjectionSnapshots(
                platformRestClient,
                json,
                new ProjectionCodec(json),
                Map.of(),
                null,
                new HttpProjectionSnapshots.Endpoint(sourceUrl(ProjectionSource.SKILLS), "test-skill-token"));
    }

    private Map<String, Object> capability(List<Map<String, UUID>> pairs) {
        return Map.of(
                "tutorUserId",
                TUTOR,
                "teachingPairs",
                pairs,
                "skillIds",
                List.of(id(88)),
                "updatedAt",
                "2030-01-01T00:00:00Z");
    }

    @Test
    void skillOwnerSnapshotPreservesPairsAndClearsRemovedCapabilities() throws Exception {
        seed();
        var adapter = skillAdapter();
        var operations = new ProjectionUseCase(index, jobs, adapter, Set.of(ProjectionSource.SKILLS));
        var pairs =
                List.of(Map.of("subjectId", MATH, "gradeId", GRADE12), Map.of("subjectId", id(77), "gradeId", GRADE10));
        resetSource(
                ProjectionSource.SKILLS, Map.of("capability", capability(pairs), "expectedToken", "test-skill-token"));
        operations.refreshSkills(TUTOR);
        refresh();
        assertCount("tutors?subjectId=" + MATH + "&gradeId=" + GRADE12, 1);
        assertCount("tutors?subjectId=" + MATH + "&gradeId=" + GRADE10, 0);
        assertThat(adapter.skills(TUTOR).capabilities())
                .allSatisfy(c -> assertThat(c.skillIds()).isEmpty());
        resetSource(ProjectionSource.SKILLS, Map.of("capability", capability(List.of())));
        operations.refreshSkills(TUTOR);
        refresh();
        assertCount("tutors?subjectId=" + MATH, 0);
        assertCount("tutors", 1);
    }

    @Test
    void skillOwnerFailuresNeverReplaceExistingProjectionWithEmptyData() throws Exception {
        seed();
        var operations = new ProjectionUseCase(index, jobs, skillAdapter(), Set.of(ProjectionSource.SKILLS));
        for (var scenario : List.of(
                Map.<String, Object>of("errorStatus", 503),
                Map.<String, Object>of("errorStatus", 404),
                Map.<String, Object>of("errorStatus", 502, "html", true),
                Map.<String, Object>of("delayMs", 2500),
                Map.<String, Object>of("expectedToken", "different-token"),
                Map.<String, Object>of(
                        "capability", Map.of("tutorUserId", SECOND, "teachingPairs", List.of(), "skillIds", List.of())),
                Map.<String, Object>of("capability", Map.of("tutorUserId", TUTOR)),
                Map.<String, Object>of("capability", capability(List.of(Map.of("subjectId", MATH)))))) {
            resetSource(ProjectionSource.SKILLS, scenario);
            assertThatThrownBy(() -> operations.refreshSkills(TUTOR)).isInstanceOf(SearchFailure.class);
            refresh();
            assertCount("tutors?subjectId=" + MATH + "&gradeId=" + GRADE10, 1);
        }
    }

    @Autowired
    org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory<String, String> searchKafkaListenerFactory;

    @Test
    void skillKafkaInvalidationsReadCurrentOwnerStateAndCannotResurrectHiddenTutor() throws Exception {
        seed();
        var operations = new ProjectionUseCase(index, jobs, skillAdapter(), Set.of(ProjectionSource.SKILLS));
        var listener = new SkillNotificationConsumer(json, operations);
        var container = searchKafkaListenerFactory.createContainer("skill.events");
        container.getContainerProperties().setGroupId("search-skill-contract-test-" + UUID.randomUUID());
        container.getContainerProperties().setMessageListener((org.springframework.kafka.listener.MessageListener<
                        String, String>)
                listener::consume);
        try {
            container.start();
            await().atMost(Duration.ofSeconds(20))
                    .until(() -> container.getAssignedPartitions() != null
                            && !container.getAssignedPartitions().isEmpty());
            var event = Map.of(
                    "eventId",
                    UUID.randomUUID(),
                    "eventVersion",
                    1,
                    "eventType",
                    "skill.tutor.capability.updated",
                    "producer",
                    "skill-service",
                    "occurredAt",
                    "2020-01-01T00:00:00Z",
                    "payload",
                    Map.of("tutorUserId", TUTOR));
            resetSource(
                    ProjectionSource.SKILLS,
                    Map.of("capability", capability(List.of(Map.of("subjectId", MATH, "gradeId", GRADE12)))));
            kafka.send("skill.events", TUTOR.toString(), json.writeValueAsString(event))
                    .get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                refresh();
                assertCount("tutors?subjectId=" + MATH + "&gradeId=" + GRADE12, 1);
            });
            // Replay the identical old notification: fetch current state, never replay stale data.
            resetSource(ProjectionSource.SKILLS, Map.of("capability", capability(List.of())));
            kafka.send("skill.events", TUTOR.toString(), json.writeValueAsString(event))
                    .get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                refresh();
                assertCount("tutors?subjectId=" + MATH, 0);
            });
            projections.apply(new ProjectionChange(
                    TUTOR,
                    ProjectionSource.PROFILE,
                    50,
                    new ProjectionData.Profile(false, null, null, null, null, null)));
            resetSource(
                    ProjectionSource.SKILLS,
                    Map.of("capability", capability(List.of(Map.of("subjectId", MATH, "gradeId", GRADE10)))));
            kafka.send("skill.events", TUTOR.toString(), json.writeValueAsString(event))
                    .get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(15)).until(() -> requestCount(ProjectionSource.SKILLS) > 0);
            // Wait for the actual ES write, not just the HTTP fetch, before asserting visibility.
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                var document = body(request("GET", elasticUrl() + "/tutors-read/_doc/" + TUTOR, null, null));
                assertThat(document.path("_source")
                                .path("skills")
                                .path("capabilities")
                                .size())
                        .isEqualTo(1);
                refresh();
                assertCount("tutors", 0);
            });
        } finally {
            container.stop();
        }
    }

    @Test
    void failedLiveWriteDisqualifiesTargetBeforeAnyCutover() throws Exception {
        seed();
        var job = rebuilds.start(IndexType.TUTORS);
        index.create(IndexType.TUTORS, job.targetIndex());
        jobs.transition(job.id(), RebuildJob.Status.RUNNING, 0, 0, null);
        assertThat(request("POST", elasticUrl() + "/" + job.targetIndex() + "/_close", null, null)
                        .statusCode())
                .isEqualTo(200);
        assertThatThrownBy(() -> projections.apply(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 2, profile())))
                .isInstanceOf(SearchFailure.class);
        assertThat(rebuilds.get(job.id()).status()).isEqualTo(RebuildJob.Status.FAILED);
        assertThat(rebuilds.get(job.id()).failedDocuments()).isEqualTo(1);
        rebuilds.runPending();
        assertThat(index.current(IndexType.TUTORS)).isEqualTo(job.sourceIndex());
        refresh();
        assertCount("tutors", 1);
    }

    @Test
    void fullRestoreAfterLossOfServingIndexUsesOwnerExportAndFreshBootstrap() throws Exception {
        seed();
        exportFixtures();
        String lost = index.current(IndexType.OPPORTUNITIES);
        String historical = "opportunities-v1-retained-history";
        index.create(IndexType.OPPORTUNITIES, historical);
        index.apply(historical, new ProjectionChange(SECOND, ProjectionSource.OPPORTUNITY, 1, opportunity("OPEN")));
        assertThat(request("DELETE", elasticUrl() + "/" + lost, null, null).statusCode())
                .isEqualTo(200);
        assertThat(api("GET", "/api/v1/search/opportunities", tutor, null).statusCode())
                .isEqualTo(503);
        var job = rebuilds.start(IndexType.OPPORTUNITIES);
        assertThat(job.sourceIndex()).contains("-v1-bootstrap-").isNotEqualTo(historical);
        assertCount("opportunities", 0);
        rebuilds.runPending();
        assertThat(rebuilds.get(job.id()).status()).isEqualTo(RebuildJob.Status.SUCCEEDED);
        assertCount("opportunities", 1);
        var result = body(api("GET", "/api/v1/search/opportunities", tutor, null));
        assertThat(result.path("items").get(0).path("id").asText()).isEqualTo(OPPORTUNITY.toString());
    }

    @Test
    void unavailableElasticsearchIs503InsteadOfAnEmptySuccessfulSearch() throws Exception {
        seed();
        String current = index.current(IndexType.TUTORS);
        assertThat(request("POST", elasticUrl() + "/" + current + "/_close", null, null)
                        .statusCode())
                .isEqualTo(200);
        try {
            var response = api("GET", "/api/v1/search/tutors", learner, null);
            assertThat(response.statusCode()).isEqualTo(503);
            assertThat(body(response).path("status").asInt()).isEqualTo(503);
            assertThat(body(response).has("items")).isFalse();
        } finally {
            assertThat(request("POST", elasticUrl() + "/" + current + "/_open", null, null)
                            .statusCode())
                    .isEqualTo(200);
        }
        refresh();
        assertCount("tutors", 1);
    }

    @Test
    void savedPostmanRequestsExerciseTheRealApplication() throws Exception {
        seed();
        var directory = java.nio.file.Path.of("target/postman");
        java.nio.file.Files.createDirectories(directory);
        var environment = directory.resolve("test.environment.yaml");
        var values = new ArrayList<Map<String, Object>>();
        for (var variable : Map.of(
                        "baseUrl",
                        "http://127.0.0.1:" + port,
                        "learnerToken",
                        learner,
                        "tutorToken",
                        tutor,
                        "operatorToken",
                        operator)
                .entrySet()) {
            values.add(Map.of(
                    "key",
                    variable.getKey(),
                    "value",
                    variable.getValue(),
                    "enabled",
                    true,
                    "type",
                    variable.getKey().endsWith("Token") ? "secret" : "default"));
        }
        java.nio.file.Files.writeString(
                environment, json.writeValueAsString(Map.of("name", "Ephemeral Search test", "values", values)));
        var command = new ArrayList<>(List.of(
                "postman",
                "collection",
                "run",
                "postman/collections/search-service",
                "-e",
                environment.toString(),
                "--no-report-events"));
        for (String name : List.of(
                "tutors",
                "tutors-filtered",
                "opportunities",
                "empty-match",
                "invalid-range",
                "unauthenticated",
                "wrong-role",
                "list-rebuilds")) {
            command.add("-i");
            command.add(name);
        }
        Process process = null;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(directory.resolve("run.log").toFile())
                    .start();
            assertThat(process.waitFor(45, TimeUnit.SECONDS))
                    .as("Postman run completed")
                    .isTrue();
            assertThat(process.exitValue())
                    .as(java.nio.file.Files.readString(directory.resolve("run.log")))
                    .isZero();
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            java.nio.file.Files.deleteIfExists(environment);
        }
        // Reusable OpenAPI validation can consume these actual HTTP responses after the test.
        java.nio.file.Files.writeString(
                directory.resolve("http-samples.json"),
                json.writeValueAsString(Map.of(
                        "TutorPage", body(api("GET", "/api/v1/search/tutors", learner, null)),
                        "OpportunityPage", body(api("GET", "/api/v1/search/opportunities", tutor, null)),
                        "Problem", body(api("GET", "/api/v1/search/tutors?size=0", learner, null)))));
    }

    void seed() {
        changes().forEach(projections::apply);
        refresh();
    }

    void refresh() {
        for (var type : IndexType.values()) index.refreshAndCount(type.alias());
    }

    void exportFixtures() throws Exception {
        for (var source : ProjectionSource.values())
            resetSource(
                    source,
                    Map.of(
                            "items",
                            changes().stream()
                                    .filter(c -> c.source() == source)
                                    .map(this::payload)
                                    .toList()));
    }

    Map<String, Object> payload(ProjectionChange change) {
        return Map.of("id", change.id(), "revision", change.revision(), "snapshot", change.snapshot());
    }

    void publish(ProjectionChange change) throws Exception {
        var envelope = Map.of(
                "eventId",
                UUID.randomUUID(),
                "eventVersion",
                1,
                "eventType",
                change.source().eventType(),
                "occurredAt",
                Instant.now(),
                "producer",
                change.source().producer(),
                "payload",
                payload(change));
        kafka.send(change.source().topic(), change.id().toString(), json.writeValueAsString(envelope))
                .get(10, TimeUnit.SECONDS);
    }

    void resetSource(ProjectionSource source, Map<String, ?> data) throws Exception {
        assertThat(request("POST", sourceUrl(source) + "/__test/reset", null, data)
                        .statusCode())
                .isEqualTo(200);
    }

    int requestCount(ProjectionSource source) throws Exception {
        return body(request("GET", sourceUrl(source) + "/__test/stats", null, null))
                .path("requests")
                .asInt();
    }

    void assertCount(String path, int count) throws Exception {
        var response = api("GET", "/api/v1/search/" + path, path.startsWith("tutors") ? learner : tutor, null);
        assertThat(response.statusCode()).as(path + " " + response.body()).isEqualTo(200);
        assertThat(body(response).path("items").size()).as(path).isEqualTo(count);
    }

    HttpResponse<String> api(String method, String path, String token, Object data) throws Exception {
        return request(method, "http://127.0.0.1:" + port + path, token, data);
    }

    HttpResponse<String> request(String method, String url, String token, Object data) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (data != null) builder.header("Content-Type", "application/json");
        return HTTP.send(
                builder.method(
                                method,
                                data == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(data)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    JsonNode body(HttpResponse<String> response) throws Exception {
        return json.readTree(response.body());
    }
}
