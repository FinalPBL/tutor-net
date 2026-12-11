package com.tutornet.profile.integration;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.profile.adapter.out.storage.S3MockObjectStorageTestConfiguration;
import com.tutornet.profile.application.port.in.command.CreatedEvent;
import com.tutornet.profile.application.port.in.command.ProvisionedEvent;
import com.tutornet.profile.application.usecase.ProvisioningService;
import com.tutornet.profile.platform.persistence.outbox.OutboxPublisherJob;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
@Import(S3MockObjectStorageTestConfiguration.class)
class ProfileApiIT {
    static {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;

    @Test
    void openApiCoversEveryControllerOperation() throws Exception {
        Set<String> actual = new TreeSet<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            if (handler.getBeanType().getPackageName().equals("com.tutornet.profile.adapter.in.web")) {
                for (String path : mapping.getPathPatternsCondition().getPatternValues()) {
                    for (var method : mapping.getMethodsCondition().getMethods())
                        actual.add(method.name() + " " + path);
                }
            }
        });
        Set<String> documented = new TreeSet<>();
        var paths = JSON.readTree(java.nio.file.Files.readString(java.nio.file.Path.of("docs/openapi.json")))
                .get("paths");
        for (String path : paths.propertyNames()) {
            if (path.equals("/actuator/health")) continue;
            for (String method : paths.get(path).propertyNames())
                documented.add(method.toUpperCase(Locale.ROOT) + " " + path);
        }
        assertThat(actual).isEqualTo(documented);
    }

    @Test
    void adminSeesDisabledProfileAsHidden() throws Exception {
        UUID target = tutor(), admin = user("ADMIN");
        identities.put(
                target.toString(),
                Map.of("userId", target, "roles", List.of("TUTOR"), "accountEnabled", false, "version", 2));
        var response = expect(request("GET", "/api/v1/admin/profiles/" + target, token(admin), null), 200);
        assertThat(response.at("/tutor/visibility").asString()).isEqualTo("HIDDEN");
        expect(request("GET", "/api/v1/admin/profiles/" + UUID.randomUUID(), token(admin), null), 404);
    }

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("profile_test")
            .withUsername("postgres")
            .withPassword("postgres")
            .withEnv("TZ", "Asia/Ho_Chi_Minh");

    @Container
    static PostgreSQLContainer reference = new PostgreSQLContainer("postgres:17")
            .withEnv("TZ", "Asia/Ho_Chi_Minh")
            .withInitScript("reference/Service-Profile.sql");

    @Container
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.0");

    @Container
    static GenericContainer<?> s3mock = new GenericContainer<>("adobe/s3mock:latest")
            .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "profile-v2")
            .withExposedPorts(9090);

    @Autowired
    jakarta.persistence.EntityManager store;

    @Autowired
    com.tutornet.profile.platform.persistence.outbox.OutboxPersistenceService outboxPersistence;

    @Autowired
    OutboxPublisherJob publisher;

    @Autowired
    com.tutornet.profile.application.port.out.ProfileRepository profileRepository;

    @Autowired
    com.tutornet.profile.application.port.out.CertificateRepository certificateRepository;

    @Autowired
    com.tutornet.profile.application.port.out.ProfileQueries profileQueries;

    @Autowired
    com.tutornet.profile.application.usecase.AvatarService files;

    @Autowired
    com.tutornet.profile.adapter.out.storage.ObjectStorage storage;

    @Autowired
    com.tutornet.profile.adapter.out.storage.OrphanCleaner cleaner;

    @Autowired
    com.tutornet.profile.application.port.out.EventJournal outbox;

    @Autowired
    ObjectMapper mapper;

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final Map<String, Map<String, Object>> identities = new ConcurrentHashMap<>();
    static final Set<String> timeouts = ConcurrentHashMap.newKeySet();
    static volatile boolean invalidIdentityCredentials;
    static final RSAKey KEY = key();
    static HttpServer identity;
    static ExecutorService identityThreads;
    static String issuer;

    @Autowired
    Environment env;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    KafkaTemplate<String, String> producer;

    @Autowired
    ProvisioningService provisioning;

    @Autowired
    PlatformTransactionManager transactions;

    final HttpClient http = HttpClient.newHttpClient();

    static RSAKey key() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-key").generate();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry r) throws Exception {
        identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identityThreads = Executors.newCachedThreadPool();
        identity.setExecutor(identityThreads);
        issuer = "http://127.0.0.1:" + identity.getAddress().getPort();
        identity.createContext("/", exchange -> {
            int status = 200;
            String body;
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/.well-known/jwks.json")) body = new JWKSet(KEY.toPublicJWK()).toString();
            else if (!("Basic " + Base64.getEncoder().encodeToString("test:test".getBytes(StandardCharsets.UTF_8)))
                            .equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    || invalidIdentityCredentials) {
                status = 401;
                body = "{}";
            } else {
                String id = path.split("/")[4];
                if (timeouts.contains(id))
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                var value = identities.get(id);
                if (value == null) {
                    status = 404;
                    body = "{}";
                } else body = JSON.writeValueAsString(value);
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            try {
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally {
                exchange.close();
            }
        });
        identity.start();
        r.add("platform.security.mode", () -> "JWT");
        r.add("platform.security.jwt-issuer-uri", () -> issuer);
        r.add("platform.http-client.connect-timeout", () -> "1s");
        r.add("platform.http-client.read-timeout", () -> "2s");
        r.add("platform.messaging.outbox.poll-interval", () -> "3600000");
        r.add("spring.datasource.url", () -> postgres.getJdbcUrl() + "?options=-c%20TimeZone=Asia/Ho_Chi_Minh");
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
        r.add("test.s3.endpoint", () -> "http://" + s3mock.getHost() + ":" + s3mock.getMappedPort(9090));
        r.add("profile.storage.bucket", () -> "profile-v2");
        r.add("profile.storage.cleanup-age-seconds", () -> 60);
        r.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        r.add("identity.base-url", () -> issuer);
        r.add("identity.issuer", () -> issuer);
        r.add("identity.jwks-uri", () -> issuer + "/.well-known/jwks.json");
        r.add("identity.audience", () -> "tutornet-api");
        r.add("identity.client-id", () -> "test");
        r.add("identity.client-secret", () -> "test");
    }

    @AfterAll
    static void shutdownIdentity() {
        if (identity != null) identity.stop(0);
        if (identityThreads != null) identityThreads.shutdownNow();
    }

    UUID user(String... roles) {
        var id = UUID.randomUUID();
        identities.put(
                id.toString(),
                Map.of("userId", id.toString(), "roles", List.of(roles), "accountEnabled", true, "version", 1));
        return id;
    }

    String token(UUID user) throws Exception {
        return token(user, KEY, "tutornet-api", issuer, Instant.now().plusSeconds(3600));
    }

    String token(UUID user, RSAKey key, String aud, String iss, Instant exp) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject(user.toString())
                .issuer(iss)
                .audience(aud)
                .issueTime(Date.from(Instant.now().minusSeconds(7200)))
                .expirationTime(Date.from(exp))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID("test-key")
                        .build(),
                claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getProperty("local.server.port") + path))
                .timeout(Duration.ofSeconds(10));
        if (token != null) b.header("Authorization", "Bearer " + token);
        if (body != null)
            b.header("Content-Type", method.equals("PATCH") ? "application/merge-patch+json" : "application/json");
        return http.send(
                b.method(
                                method,
                                body == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    JsonNode expect(HttpResponse<String> res, int status) {
        assertThat(res.statusCode()).as(res.body()).isEqualTo(status);
        return JSON.readTree(res.body());
    }

    ProvisionedEvent event(UUID id, UUID eventId) {
        return new ProvisionedEvent(
                eventId,
                "identity.user.provisioned",
                1,
                "identity-local",
                null,
                Instant.now(),
                null,
                null,
                new ProvisionedEvent.Data(id, "Initial Name"));
    }

    void provision(UUID id) {
        provisioning.provision(event(id, UUID.randomUUID()));
    }

    CreatedEvent createdEvent(UUID id, UUID eventId) {
        return new CreatedEvent(
                eventId,
                "identity.user.created",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(id));
    }

    @Test
    void createdEventCreatesPendingProfileThatOwnerCanComplete() throws Exception {
        UUID id = user("LEARNER");
        String jwt = token(id);
        producer.send(
                        "identity.user-events.v1",
                        id.toString(),
                        JSON.writeValueAsString(createdEvent(id, UUID.randomUUID())))
                .get();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
                        jdbc.queryForObject("SELECT count(*) FROM user_profiles WHERE user_id=?", Integer.class, id))
                .isEqualTo(1));
        var pending = expect(request("GET", me, jwt, null), 200);
        assertThat(pending.get("fullName").isNull()).isTrue();
        assertThat(pending.get("onboardingStatus").asString()).isEqualTo("PENDING");
        expect(request("GET", "/api/v1/learners/" + id, null, null), 401);
        expect(request("GET", "/api/v1/learners/" + id, jwt, null), 404);
        var projectionClaims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience("tutornet-api")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .claim("client_id", "search-local")
                .claim("scope", "profile.projection.read")
                .build();
        var projectionJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID("test-key")
                        .build(),
                projectionClaims);
        projectionJwt.sign(new RSASSASigner(KEY));
        var projection = expect(request("GET", "/internal/v1/profiles/" + id, projectionJwt.serialize(), null), 200);
        assertThat(projection.get("tutorPublic").asBoolean()).isFalse();
        assertThat(projection.get("tutor").isNull()).isTrue();
        var completed = expect(request("PATCH", me, jwt, "{\"fullName\":\"Completed Name\"}"), 200);
        assertThat(completed.get("onboardingStatus").asString()).isEqualTo("COMPLETED");
        producer.send("identity.user-events.v1", id.toString(), JSON.writeValueAsString(event(id, UUID.randomUUID())))
                .get();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(expect(request("GET", me, jwt, null), 200)
                        .get("fullName")
                        .asString())
                .isEqualTo("Completed Name"));
    }

    String me = "/api/v1/profiles/me";

    UUID tutor() throws Exception {
        UUID id = user("TUTOR");
        provision(id);
        expect(request("PATCH", me, token(id), "{\"tutor\":{\"teachingMode\":\"ONLINE\",\"experienceYears\":0}}"), 200);
        return id;
    }

    long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    @Test
    void schemaMatchesOriginalSqlIncludingConstraintsAndComments() throws Exception {
        var ref = new org.springframework.jdbc.core.JdbcTemplate(
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                        reference.getJdbcUrl(), reference.getUsername(), reference.getPassword()));
        ref.execute("ALTER TABLE tutor_profiles ADD COLUMN explicit_application BOOLEAN NOT NULL DEFAULT FALSE");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM information_schema.tables WHERE table_schema='public'", Integer.class))
                .isEqualTo(11);
        for (String sql : List.of(
                "SELECT"
                        + " table_name,column_name,data_type,is_nullable,character_maximum_length,numeric_precision,numeric_scale,datetime_precision,column_default"
                        + " FROM information_schema.columns WHERE table_schema='public' ORDER BY"
                        + " table_name,ordinal_position",
                "SELECT tablename,indexname,indexdef FROM pg_indexes WHERE schemaname='public' ORDER BY"
                        + " tablename,indexname",
                "SELECT c.relname,k.conname,pg_get_constraintdef(k.oid) AS definition FROM"
                        + " pg_constraint k JOIN pg_class c ON k.conrelid=c.oid JOIN pg_namespace n ON"
                        + " c.relnamespace=n.oid WHERE n.nspname='public' ORDER BY c.relname,k.conname",
                "SELECT c.relname,obj_description(c.oid) AS comment FROM pg_class c JOIN pg_namespace n"
                        + " ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind='r' ORDER BY"
                        + " c.relname"))
            assertThat(jdbc.queryForList(sql).stream()
                            .filter(row -> !row.values().stream()
                                    .anyMatch(v -> v != null
                                            && (v.toString().contains("platform_outbox")
                                                    || v.toString().contains("flyway_schema_history"))))
                            .toList())
                    .isEqualTo(ref.queryForList(sql).stream()
                            .filter(row -> !row.values().stream()
                                    .anyMatch(v -> v != null && v.toString().contains("outbox_events")))
                            .toList());
    }

    @Test
    void provisionViaKafkaIsIdempotentAndPreservesEditedName() throws Exception {
        UUID id = user("TUTOR");
        String jwt = token(id);
        expect(request("GET", me, jwt, null), 409);
        var e = event(id, UUID.randomUUID());
        String value = JSON.writeValueAsString(e);
        producer.send("identity.user-events.v1", id.toString(), value).get();
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
                        jdbc.queryForObject("SELECT count(*) FROM user_profiles WHERE user_id=?", Integer.class, id))
                .isEqualTo(1));
        expect(request("PATCH", me, jwt, "{\"fullName\":\"Edited\"}"), 200);
        producer.send("identity.user-events.v1", id.toString(), value).get();
        provisioning.provision(event(id, UUID.randomUUID()));
        assertThat(expect(request("GET", me, jwt, null), 200).get("fullName").asString())
                .isEqualTo("Edited");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?", Integer.class, id.toString()))
                .isEqualTo(2);
    }

    @Test
    void createdEventsAreConcurrentAndIdempotent() throws Exception {
        UUID id = user("LEARNER");
        String value = JSON.writeValueAsString(createdEvent(id, UUID.randomUUID()));
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (int i = 0; i < 8; i++) {
                futures.add(pool.submit(() -> producer.send("identity.user-events.v1", id.toString(), value)
                        .get()));
            }
            for (var future : futures) future.get(20, TimeUnit.SECONDS);
        }
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
                        jdbc.queryForObject("SELECT count(*) FROM user_profiles WHERE user_id=?", Integer.class, id))
                .isEqualTo(1));
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?", Integer.class, id.toString()))
                .isEqualTo(1);
    }

    @Test
    void requiredSqlFieldsAndAtomicMergedPatch() throws Exception {
        UUID u = user("LEARNER", "TUTOR");
        provision(u);
        String jwt = token(u);
        expect(request("PATCH", me, jwt, "{\"fullName\":null}"), 422);
        expect(request("PATCH", me, jwt, "{\"tutor\":{\"experienceYears\":0}}"), 422);
        var r = expect(
                request(
                        "PATCH",
                        me,
                        jwt,
                        "{\"learner\":{\"currentGrade\":\"10\"},\"tutor\":{\"experienceYears\":0,\"teachingMode\":\"BOTH\"}}"),
                200);
        assertThat(r.at("/tutor/visibility").asString()).isEqualTo("PUBLIC");
        assertThat(r.at("/tutor/verificationStatus").asString()).isEqualTo("PENDING");
        long out = count("platform_outbox_event");
        expect(
                request(
                        "PATCH",
                        me,
                        jwt,
                        "{\"fullName\":\"Rollback\",\"learner\":{\"currentGrade\":\"12\"},\"tutor\":{\"experienceYears\":-1}}"),
                422);
        r = expect(request("GET", me, jwt, null), 200);
        assertThat(r.get("fullName").asString()).isEqualTo("Initial Name");
        assertThat(r.at("/learner/currentGrade").asString()).isEqualTo("10");
        assertThat(count("platform_outbox_event")).isEqualTo(out);
    }

    @Test
    void hideRestoreAndPublicRoles() throws Exception {
        UUID t = tutor();
        String jwt = token(t);
        expect(request("GET", "/api/v1/tutors/" + t, null, null), 200);
        expect(request("PATCH", me, jwt, "{\"tutor\":{\"experienceYears\":null}}"), 200);
        expect(request("GET", "/api/v1/tutors/" + t, null, null), 404);
        expect(request("PATCH", me, jwt, "{\"bio\":\"New bio\"}"), 200);
        assertThat(expect(request("GET", me, jwt, null), 200)
                        .at("/tutor/experienceYears")
                        .isNull())
                .isTrue();
        expect(request("PATCH", me, jwt, "{\"tutor\":{\"experienceYears\":0}}"), 200);
        expect(request("GET", "/api/v1/tutors/" + t, null, null), 200);
        UUID l = user("LEARNER");
        provision(l);
        expect(request("PATCH", me, token(l), "{\"learner\":{\"currentGrade\":\"10\"}}"), 200);
        expect(request("GET", "/api/v1/learners/" + l, null, null), 401);
        expect(request("GET", "/api/v1/learners/" + l, jwt, null), 200);
        expect(request("PATCH", me, token(l), "{\"learner\":{\"currentGrade\":null}}"), 200);
        expect(request("GET", "/api/v1/learners/" + l, jwt, null), 404);
    }

    @Test
    void ownershipAndRoleCannotBeOverridden() throws Exception {
        UUID a = tutor(), b = tutor(), l = user("LEARNER");
        provision(l);
        String path = me + "/tutor/experiences";
        String child = expect(request("POST", path, token(a), "{\"title\":\"Teacher\"}"), 201)
                .get("id")
                .asString();
        for (String method : List.of("GET", "PATCH", "DELETE"))
            expect(
                    request(
                            method,
                            path + "/" + child,
                            token(b),
                            method.equals("PATCH") ? "{\"title\":\"Stolen\"}" : null),
                    404);
        expect(request("PATCH", me, token(l), "{\"tutor\":{\"verificationStatus\":\"VERIFIED\"}}"), 422);
        for (String field : List.of("userId", "roles", "visibility", "profileId"))
            expect(request("PATCH", me, token(a), "{\"" + field + "\":null}"), 422);
        expect(request("PATCH", me, token(a), "{\"tutor\":{\"verificationStatus\":\"VERIFIED\"}}"), 422);
    }

    @Test
    void educationExperienceDatesAndResetVerification() throws Exception {
        UUID t = tutor(), admin = user("ADMIN");
        String jwt = token(t), adminJwt = token(admin), base = me + "/educations";
        expect(
                request("POST", "/api/v1/admin/tutors/" + t + "/verification", adminJwt, "{\"status\":\"VERIFIED\"}"),
                200);
        String id = expect(
                        request(
                                "POST",
                                base,
                                jwt,
                                "{\"institutionName\":\"University\",\"startYear\":2020,\"endYear\":2024}"),
                        201)
                .get("id")
                .asString();
        assertThat(expect(request("GET", me, jwt, null), 200)
                        .at("/tutor/verificationStatus")
                        .asString())
                .isEqualTo("PENDING");
        expect(request("PATCH", base + "/" + id, jwt, "{\"endYear\":2019}"), 422);
        expect(request("PATCH", base + "/" + id, jwt, "{\"degree\":\"BSc\",\"endYear\":null}"), 200);
        expect(request("DELETE", base + "/" + id, jwt, null), 204);
        base = me + "/tutor/experiences";
        expect(request("POST", base, jwt, "{\"startDate\":\"2024-01-01\",\"endDate\":\"2023-01-01\"}"), 422);
        id = expect(request("POST", base, jwt, "{\"organization\":\"School\",\"startDate\":\"2020-01-01\"}"), 201)
                .get("id")
                .asString();
        expect(request("GET", base + "/" + id, jwt, null), 200);
        expect(request("DELETE", base + "/" + id, jwt, null), 204);
    }

    @Test
    void ratesUseVndPositivePrecisionAndUniqueBillingUnit() throws Exception {
        UUID t = tutor();
        String jwt = token(t), path = me + "/tutor/rates/HOUR";
        for (String value : List.of("0", "-1", "0.001", "10000000000", "\"200\""))
            expect(request("PUT", path, jwt, "{\"amount\":" + value + "}"), 422);
        String id = expect(request("PUT", path, jwt, "{\"amount\":150000}"), 200)
                .get("id")
                .asString();
        assertThat(expect(request("PUT", path, jwt, "{\"amount\":200000.50}"), 200)
                        .get("id")
                        .asString())
                .isEqualTo(id);
        assertThat(expect(request("GET", me + "/tutor/rates", jwt, null), 200).size())
                .isEqualTo(1);
        expect(request("PUT", me + "/tutor/rates/INVALID", jwt, "{\"amount\":1}"), 422);
        expect(request("DELETE", path, jwt, null), 204);
    }

    UUID location() {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO locations(id,country,province,district,created_at,updated_at)"
                        + " VALUES(?,'VN','City','District',now(),now())",
                id);
        return id;
    }

    @Test
    void publicLocationsAndAreaReplacementAreAtomic() throws Exception {
        UUID loc = location(), t = tutor();
        String jwt = token(t);
        expect(request("GET", "/api/v1/locations/" + loc, null, null), 200);
        expect(request("GET", "/api/v1/locations?page=-1", null, null), 400);
        expect(request("GET", "/api/v1/locations/not-uuid", null, null), 400);
        expect(request("GET", "/api/v1/locations/" + UUID.randomUUID(), null, null), 404);
        expect(request("PATCH", me, jwt, "{\"locationId\":\"43\"}"), 422);
        expect(request("PATCH", me, jwt, "{\"locationId\":\"" + loc + "\"}"), 200);
        String path = me + "/tutor/teaching-areas";
        expect(request("PUT", path, jwt, "{\"locationIds\":[\"" + loc + "\"]}"), 200);
        expect(request("PUT", path, jwt, "{\"locationIds\":[\"" + UUID.randomUUID() + "\"]}"), 422);
        assertThat(expect(request("GET", path, jwt, null), 200).size()).isEqualTo(1);
        expect(request("PUT", path, jwt, "{\"locationIds\":[]}"), 200);
    }

    @Test
    void adminWorkflowAndResubmission() throws Exception {
        UUID t = tutor(), admin = user("ADMIN");
        String jwt = token(t), a = token(admin), path = "/api/v1/admin/tutors/" + t + "/verification";
        expect(request("GET", "/api/v1/admin/profiles", jwt, null), 403);
        expect(request("GET", "/api/v1/admin/profiles", a, null), 200);
        expect(request("POST", path, a, "{\"status\":\"REJECTED\"}"), 200);
        expect(request("GET", "/api/v1/tutors/" + t, null, null), 200);
        expect(request("POST", path, a, "{\"status\":\"VERIFIED\"}"), 409);
        expect(request("POST", me + "/tutor/verification-requests", jwt, null), 200);
        expect(request("POST", path, a, "{\"status\":\"VERIFIED\"}"), 200);
        expect(request("PATCH", me, jwt, "{\"bio\":\"Does not reset\"}"), 200);
        assertThat(expect(request("GET", me, jwt, null), 200)
                        .at("/tutor/verificationStatus")
                        .asString())
                .isEqualTo("VERIFIED");
        expect(request("PATCH", me, jwt, "{\"fullName\":\"Changed name\"}"), 200);
        assertThat(expect(request("GET", me, jwt, null), 200)
                        .at("/tutor/verificationStatus")
                        .asString())
                .isEqualTo("PENDING");
    }

    @Test
    void learnerSubmitsPrivateApplicationAndReceivesDecisionEventsAfterResubmission() throws Exception {
        UUID learner = user("LEARNER"), observer = user("LEARNER"), administrator = user("ADMIN");
        provision(learner);
        String owner = token(learner), other = token(observer), admin = token(administrator);
        String submit = me + "/tutor/verification-requests";
        String decision = "/api/v1/admin/tutors/" + learner + "/verification";
        String publicProfile = "/api/v1/tutors/" + learner;
        String verified = "{\"status\":\"VERIFIED\"}";
        String rejected = "{\"status\":\"REJECTED\"}";

        var draft = expect(
                request(
                        "PATCH",
                        me,
                        owner,
                        "{\"fullName\":\"New applicant\",\"tutor\":{\"experienceYears\":2,\"teachingMode\":\"ONLINE\"}}"),
                200);
        assertThat(draft.at("/tutor/verificationStatus").asString()).isEqualTo("DRAFT");
        assertThat(draft.at("/tutor/visibility").asString()).isEqualTo("HIDDEN");
        String certificate = expect(
                        upload(
                                "POST",
                                me + "/tutor/certificates",
                                owner,
                                png(),
                                "{\"certificateName\":\"Applicant certificate\"}"),
                        201)
                .path("id")
                .asString();
        String file = publicProfile + "/certificates/" + certificate + "/file";
        expect(request("GET", file, owner, null), 200);
        expect(request("GET", file, other, null), 404);
        expect(request("GET", publicProfile, other, null), 404);
        expect(request("POST", decision, admin, verified), 409);
        assertThat(expect(request("GET", "/api/v1/admin/profiles?status=PENDING", admin, null), 200)
                        .path("items")
                        .toString())
                .doesNotContain(learner.toString());

        expect(request("POST", submit, owner, null), 200);
        expect(request("POST", submit, owner, null), 409);
        expect(request("POST", decision, other, verified), 403);
        assertThat(expect(request("GET", "/api/v1/admin/profiles?status=PENDING", admin, null), 200)
                        .path("items")
                        .toString())
                .contains(learner.toString());
        expect(request("PATCH", me, owner, "{\"tutor\":{\"experienceYears\":3}}"), 409);
        assertThat(decisionCount(learner)).isZero();

        expect(request("POST", decision, admin, rejected), 200);
        assertThat(expect(request("GET", me, owner, null), 200)
                        .at("/tutor/verificationStatus")
                        .asString())
                .isEqualTo("REJECTED");
        expect(request("GET", publicProfile, other, null), 404);
        expect(request("PATCH", me, owner, "{\"tutor\":{\"experienceYears\":3}}"), 200);
        expect(request("POST", decision, admin, verified), 409);
        expect(request("POST", submit, owner, null), 200);
        assertThat(decisionCount(learner)).isEqualTo(1);
        expect(request("POST", decision, admin, verified), 200);
        expect(request("POST", decision, admin, verified), 409);
        assertThat(expect(request("GET", me, owner, null), 200)
                        .at("/tutor/verificationStatus")
                        .asString())
                .isEqualTo("VERIFIED");
        expect(request("GET", publicProfile, other, null), 404);
        assertThat(decisionCount(learner)).isEqualTo(2);
        publisher.publishBatch();

        var props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "tutor-application-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        var statuses = new ArrayList<String>();
        var eventIds = new HashSet<String>();
        try (var consumer =
                new KafkaConsumer<String, String>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("profile.events.v1"));
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (!learner.toString().equals(record.key())) continue;
                    var event = JSON.readTree(record.value());
                    if (!"profile.tutor.verification.decided"
                            .equals(event.path("eventType").asString())) continue;
                    assertThat(event.path("eventVersion").asInt()).isEqualTo(1);
                    assertThat(event.path("producer").asString()).isEqualTo("profile-service");
                    assertThat(event.at("/payload/userId").asString()).isEqualTo(record.key());
                    assertThat(event.at("/payload/decidedBy").asString()).isEqualTo(administrator.toString());
                    assertThat(Instant.parse(event.at("/payload/decidedAt").asString()))
                            .isNotNull();
                    if (eventIds.add(event.path("eventId").asString()))
                        statuses.add(event.at("/payload/status").asString());
                }
                return statuses.size() >= 2;
            });
        }
        assertThat(statuses).containsExactly("REJECTED", "VERIFIED");

        // The stub now represents Identity after granting the approved role.
        identities.put(
                learner.toString(),
                Map.of(
                        "userId",
                        learner.toString(),
                        "roles",
                        List.of("LEARNER", "TUTOR"),
                        "accountEnabled",
                        true,
                        "version",
                        2));
        expect(request("GET", publicProfile, other, null), 200);
    }

    private int decisionCount(UUID learner) {
        return jdbc.queryForObject(
                "select count(*) from platform_outbox_event where event_type=? and message_key=?",
                Integer.class,
                "profile.tutor.verification.decided",
                learner.toString());
    }

    @Test
    void tokenFailuresDisabledAndIdentityTimeout() throws Exception {
        UUID t = tutor();
        expect(request("GET", me, null, null), 401);
        expect(request("GET", me, token(t, KEY, "wrong", issuer, Instant.now().plusSeconds(1000)), null), 401);
        expect(
                request(
                        "GET",
                        me,
                        token(t, KEY, "tutornet-api", issuer, Instant.now().minusSeconds(1000)),
                        null),
                401);
        expect(
                request(
                        "GET",
                        me,
                        token(t, key(), "tutornet-api", issuer, Instant.now().plusSeconds(1000)),
                        null),
                401);
        expect(
                request(
                        "GET",
                        me,
                        token(
                                t,
                                KEY,
                                "tutornet-api",
                                "http://wrong",
                                Instant.now().plusSeconds(1000)),
                        null),
                401);
        identities.put(
                t.toString(), Map.of("userId", t, "roles", List.of("TUTOR"), "accountEnabled", false, "version", 2));
        expect(request("GET", me, token(t), null), 403);
        expect(request("GET", "/api/v1/tutors/" + t, null, null), 404);
        UUID timeout = user("TUTOR");
        timeouts.add(timeout.toString());
        try {
            expect(request("GET", me, token(timeout), null), 503);
        } finally {
            timeouts.remove(timeout.toString());
        }
    }

    @Test
    void identityRejectsInvalidMachineCredentialsAndProfileFailsClosed() throws Exception {
        UUID t = tutor();
        invalidIdentityCredentials = true;
        try {
            expect(request("GET", me, token(t), null), 503);
        } finally {
            invalidIdentityCredentials = false;
        }
    }

    byte[] png() throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(
                new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        return bytes.toByteArray();
    }

    HttpResponse<String> upload(String method, String path, String jwt, byte[] data, String metadata) throws Exception {
        String boundary = "TestBoundary";
        var bytes = new java.io.ByteArrayOutputStream();
        if (metadata != null)
            bytes.write(("--"
                            + boundary
                            + "\r\nContent-Disposition: form-data; name=\"metadata\"\r\n\r\n"
                            + metadata
                            + "\r\n")
                    .getBytes(StandardCharsets.UTF_8));
        bytes.write(("--"
                        + boundary
                        + "\r\n"
                        + "Content-Disposition: form-data; name=\"file\"; filename=\"test.png\"\r\n"
                        + "Content-Type: image/png\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        bytes.write(data);
        bytes.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return http.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + env.getProperty("local.server.port") + path))
                        .header("Authorization", "Bearer " + jwt)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .method(method, HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray()))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void s3FilesOwnershipPublicStatusAndVerificationReset() throws Exception {
        UUID t = tutor(), other = tutor(), admin = user("ADMIN");
        String jwt = token(t), base = me + "/tutor/certificates";
        String cid = expect(upload("POST", base, jwt, png(), "{\"certificateName\":\"Certificate\"}"), 201)
                .get("id")
                .asString();
        expect(request("GET", base + "/" + cid, token(other), null), 404);
        expect(request("DELETE", base + "/" + cid, token(other), null), 404);
        var file = expect(request("GET", "/api/v1/tutors/" + t + "/certificates/" + cid + "/file", null, null), 200);
        assertThat(http.send(
                                HttpRequest.newBuilder(
                                                URI.create(file.get("url").asString()))
                                        .GET()
                                        .build(),
                                HttpResponse.BodyHandlers.ofByteArray())
                        .body())
                .isEqualTo(png());
        expect(
                request(
                        "POST",
                        "/api/v1/admin/certificates/" + cid + "/verification",
                        token(admin),
                        "{\"status\":\"VERIFIED\"}"),
                200);
        var c = expect(request("GET", base + "/" + cid, jwt, null), 200);
        assertThat(c.get("verifiedByUserId").asString()).isEqualTo(admin.toString());
        assertThat(c.has("objectKey")).isFalse();
        expect(upload("PUT", base + "/" + cid + "/file", jwt, png(), null), 200);
        c = expect(request("GET", base + "/" + cid, jwt, null), 200);
        assertThat(c.get("verificationStatus").asString()).isEqualTo("PENDING");
        assertThat(c.get("verifiedAt").isNull()).isTrue();
        expect(upload("PUT", me + "/avatar", jwt, png(), null), 200);
        expect(request("GET", "/api/v1/profiles/" + t + "/avatar", null, null), 200);
        expect(upload("PUT", me + "/avatar", jwt, "fake image".getBytes(), null), 422);
        expect(request("DELETE", me + "/avatar", jwt, null), 204);
        expect(request("DELETE", base + "/" + cid, jwt, null), 204);
    }

    @Test
    void oversizedCertificateUploadReturnsProblem() throws Exception {
        UUID t = tutor();
        var response = expect(
                upload(
                        "POST",
                        me + "/tutor/certificates",
                        token(t),
                        new byte[11 * 1024 * 1024],
                        "{\"certificateName\":\"Too large\"}"),
                413);
        assertThat(response.path("code").asString()).isEqualTo("FILE_TOO_LARGE");
        assertThat(response.path("status").asInt()).isEqualTo(413);
        assertThat(response.path("requestId").asString()).isNotBlank();
    }

    @Test
    void failedFileTransactionRemovesNewObject() throws Exception {
        UUID t = tutor();
        var tx = new TransactionTemplate(transactions);
        String[] key = {null};
        tx.executeWithoutResult(s -> {
            files.avatar(t, new com.tutornet.profile.support.TestUpload("file", "a.png", "image/png", uncheckedPng()));
            key[0] =
                    jdbc.queryForObject("SELECT avatar_object_key FROM user_profiles WHERE user_id=?", String.class, t);
            s.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT avatar_object_key FROM user_profiles WHERE user_id=?", String.class, t))
                .isNull();
        assertThatThrownBy(() -> storage.url(key[0]))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class);
    }

    byte[] uncheckedPng() {
        try {
            return png();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void storageFailureRollsBackDatabaseAndOutbox() throws Exception {
        UUID t = tutor();
        var broken = org.mockito.Mockito.mock(com.tutornet.profile.adapter.out.storage.ObjectStorage.class);
        org.mockito.Mockito.doThrow(
                        new com.tutornet.profile.application.error.ApiException(503, "STORAGE_UNAVAILABLE", "offline"))
                .when(broken)
                .put(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.anyString());
        var service = new com.tutornet.profile.application.usecase.AvatarService(
                profileRepository,
                profileQueries,
                outbox,
                new com.tutornet.profile.adapter.out.storage.TransactionalFileLifecycle(
                        broken, store, UUID::randomUUID),
                java.time.Clock.systemUTC());
        long before = count("platform_outbox_event");
        assertThatThrownBy(() -> new TransactionTemplate(transactions)
                        .executeWithoutResult(s -> service.avatar(
                                t,
                                new com.tutornet.profile.support.TestUpload(
                                        "file", "a.png", "image/png", uncheckedPng()))))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class);
        assertThat(count("platform_outbox_event")).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT avatar_object_key FROM user_profiles WHERE user_id=?", String.class, t))
                .isNull();
    }

    @Test
    void orphanCleanupRetainsReferencedObjects() throws Exception {
        UUID t = tutor();
        files.avatar(t, new com.tutornet.profile.support.TestUpload("file", "a.png", "image/png", png()));
        String active =
                jdbc.queryForObject("SELECT avatar_object_key FROM user_profiles WHERE user_id=?", String.class, t);
        String orphan = "profiles/" + t + "/" + UUID.randomUUID();
        storage.put(orphan, png(), "image/png");
        var clocked = org.mockito.Mockito.spy(storage);
        org.mockito.Mockito.doReturn(List.of(active, orphan))
                .when(clocked)
                .olderThan(org.mockito.ArgumentMatchers.any());
        new com.tutornet.profile.adapter.out.storage.OrphanCleaner(
                        store, clocked, transactions, 60, java.time.Clock.systemUTC())
                .clean();
        assertThat(storage.url(active)).containsKey("url");
        assertThatThrownBy(() -> storage.url(orphan))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class);
    }

    @Test
    void outboxPublishesAndFailureKeepsPendingRows() throws Exception {
        UUID t = tutor();
        jdbc.update("UPDATE platform_outbox_event SET next_attempt_at=NULL WHERE published_at IS NULL");
        for (int batch = 0;
                batch < 10
                        && jdbc.queryForObject(
                                        "SELECT count(*) FROM platform_outbox_event WHERE published_at IS NULL",
                                        Integer.class)
                                > 0;
                batch++) publisher.publishBatch();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE published_at IS NULL", Integer.class))
                .isZero();
        new TransactionTemplate(transactions)
                .executeWithoutResult(s -> outbox.append(new com.tutornet.profile.domain.shared.ProfileChanged(
                        t, com.tutornet.profile.domain.shared.ProfileChanged.Kind.PROFILE)));
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> broken = org.mockito.Mockito.mock(KafkaTemplate.class);
        org.mockito.Mockito.when(broken.send(
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")));
        var provider = new org.springframework.beans.factory.support.DefaultListableBeanFactory();
        provider.registerSingleton(
                "brokenPublisher",
                new com.tutornet.profile.platform.messaging.KafkaEventPublisher(
                        broken,
                        tools.jackson.databind.json.JsonMapper.builder()
                                .findAndAddModules()
                                .build()));
        new OutboxPublisherJob(
                        outboxPersistence,
                        provider.getBeanProvider(com.tutornet.profile.platform.messaging.KafkaEventPublisher.class))
                .publishBatch();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE published_at IS NULL", Integer.class))
                .isGreaterThan(0);
        jdbc.update("UPDATE platform_outbox_event SET next_attempt_at=NULL WHERE published_at IS NULL");
        for (int batch = 0;
                batch < 10
                        && jdbc.queryForObject(
                                        "SELECT count(*) FROM platform_outbox_event WHERE published_at IS NULL",
                                        Integer.class)
                                > 0;
                batch++) publisher.publishBatch();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE published_at IS NULL", Integer.class))
                .isZero();
    }

    @Test
    void transactionRollbackDoesNotLeaveProfileOrOutbox() {
        UUID u = user("TUTOR");
        new TransactionTemplate(transactions).executeWithoutResult(s -> {
            provision(u);
            s.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_profiles WHERE user_id=?", Integer.class, u))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?", Integer.class, u.toString()))
                .isZero();
    }

    @Test
    void internalProjectionRejectsUserTokensAndRevalidatesCurrentRole() throws Exception {
        UUID t = tutor();
        expect(request("GET", "/internal/v1/profiles/" + t, null, null), 401);
        expect(request("GET", "/internal/v1/profiles/" + t, token(t), null), 403);
        var claims = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience("tutornet-api")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .claim("client_id", "search-local")
                .claim("scope", "profile.projection.read")
                .build();
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID("test-key")
                        .build(),
                claims);
        jwt.sign(new RSASSASigner(KEY));
        assertThat(expect(request("GET", "/internal/v1/profiles/" + t, jwt.serialize(), null), 200)
                        .get("tutorPublic")
                        .asBoolean())
                .isTrue();
        var wrongClient = new JWTClaimsSet.Builder()
                .subject(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience("tutornet-api")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .claim("client_id", "wrong-client")
                .claim("scope", "profile.projection.read")
                .build();
        var wrongClientJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID("test-key")
                        .build(),
                wrongClient);
        wrongClientJwt.sign(new RSASSASigner(KEY));
        expect(request("GET", "/internal/v1/profiles/" + t, wrongClientJwt.serialize(), null), 403);
        identities.put(t.toString(), Map.of("userId", t, "roles", List.of(), "accountEnabled", true, "version", 2));
        assertThat(expect(request("GET", "/internal/v1/profiles/" + t, jwt.serialize(), null), 200)
                        .get("tutorPublic")
                        .asBoolean())
                .isFalse();
    }

    @Test
    void transientDatabaseFailureRetriesWithoutLosingEvent() throws Exception {
        UUID id = user("TUTOR");
        // Test-only fault injection: a sequence is nontransactional, so the first two attempts fail.
        jdbc.execute("CREATE SEQUENCE test_retry_attempts");
        jdbc.execute("CREATE FUNCTION test_retry_failure() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF"
                + " NEW.user_id='"
                + id
                + "'::uuid AND nextval('test_retry_attempts') <= 2 THEN RAISE EXCEPTION 'test transient"
                + " DB failure' USING ERRCODE='08006'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER test_retry BEFORE INSERT ON user_profiles FOR EACH ROW EXECUTE FUNCTION"
                + " test_retry_failure()");
        try {
            var event = event(id, UUID.randomUUID());
            producer.send("identity.user-events.v1", id.toString(), JSON.writeValueAsString(event))
                    .get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(25)).untilAsserted(() -> assertThat(jdbc.queryForObject(
                            "select count(*) from user_profiles where user_id=?", Integer.class, id))
                    .isEqualTo(1));
            assertThat(jdbc.queryForObject("select last_value from test_retry_attempts", Long.class))
                    .isEqualTo(3);
            assertThat(jdbc.queryForObject(
                            "select count(*) from platform_outbox_event where message_key=?",
                            Integer.class,
                            id.toString()))
                    .isEqualTo(1);
        } finally {
            jdbc.execute("DROP TRIGGER test_retry ON user_profiles");
            jdbc.execute("DROP FUNCTION test_retry_failure()");
            jdbc.execute("DROP SEQUENCE test_retry_attempts");
        }
    }

    @Test
    void concurrentProvisioningAndDedupAreAtomic() throws Exception {
        UUID id = user("TUTOR");
        var event = event(id, UUID.randomUUID());
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = new ArrayList<Future<?>>();
            for (int i = 0; i < 8; i++) futures.add(pool.submit(() -> provisioning.provision(event)));
            for (var f : futures) f.get(10, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("select count(*) from user_profiles where user_id=?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select count(*) from platform_outbox_event where message_key=?", Integer.class, id.toString()))
                .isEqualTo(1);
    }

    @Test
    void invalidEventGoesToDeadLetterWithoutCreatingProfile() throws Exception {
        var props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        UUID id = user("TUTOR");
        String malformed = "{\"eventId\":\"" + UUID.randomUUID() + "\",\"eventVersion\":99}";
        try (var consumer =
                new KafkaConsumer<String, String>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("identity.user-events.v1.DLT"));
            producer.send("identity.user-events.v1", id.toString(), malformed).get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(20)).until(() -> {
                for (var r : consumer.poll(Duration.ofMillis(500)))
                    if (r.value().equals(malformed)) return true;
                return false;
            });
        }
        assertThat(jdbc.queryForObject("select count(*) from user_profiles where user_id=?", Integer.class, id))
                .isZero();
    }

    @Test
    void invalidCreatedEventTypeVersionAndKeyGoToDeadLetter() throws Exception {
        UUID typeId = user("LEARNER");
        UUID versionId = user("LEARNER");
        UUID keyId = user("LEARNER");
        String wrongType = JSON.writeValueAsString(new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.unknown",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(typeId)));
        String wrongVersion = JSON.writeValueAsString(new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.created",
                99,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(versionId)));
        String wrongKey = JSON.writeValueAsString(createdEvent(keyId, UUID.randomUUID()));
        var expected = Set.of(wrongType, wrongVersion, wrongKey);
        var props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        var seen = new HashSet<String>();
        try (var consumer =
                new KafkaConsumer<String, String>(props, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of("identity.user-events.v1.DLT"));
            producer.send("identity.user-events.v1", typeId.toString(), wrongType)
                    .get(10, TimeUnit.SECONDS);
            producer.send("identity.user-events.v1", versionId.toString(), wrongVersion)
                    .get(10, TimeUnit.SECONDS);
            producer.send("identity.user-events.v1", UUID.randomUUID().toString(), wrongKey)
                    .get(10, TimeUnit.SECONDS);
            await().atMost(Duration.ofSeconds(20)).until(() -> {
                for (var record : consumer.poll(Duration.ofMillis(500))) seen.add(record.value());
                return seen.containsAll(expected);
            });
        }
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM user_profiles WHERE user_id IN (?,?,?)",
                        Integer.class,
                        typeId,
                        versionId,
                        keyId))
                .isZero();
    }

    @Test
    void aggregateRepositoryPreservesUnchangedChildrenAndAreaCreationTime() throws Exception {
        UUID u = tutor();
        var education = expect(
                request("POST", "/api/v1/profiles/me/educations", token(u), "{\"institutionName\":\"University\"}"),
                201);
        String id = education.get("id").asString();
        var before = expect(request("GET", "/api/v1/profiles/me/educations/" + id, token(u), null), 200);
        expect(request("PATCH", "/api/v1/profiles/me", token(u), "{\"bio\":\"Independent edit\"}"), 200);
        var after = expect(request("GET", "/api/v1/profiles/me/educations/" + id, token(u), null), 200);
        assertThat(after).isEqualTo(before);
        var publicProfile = expect(request("GET", "/api/v1/tutors/" + u, null, null), 200);
        var summary = publicProfile.get("educations").get(0);
        assertThat(summary.has("userProfileId")).isFalse();
        assertThat(summary.has("createdAt")).isFalse();
        assertThat(summary.has("updatedAt")).isFalse();
        UUID area = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO locations(id,country,province,district,created_at,updated_at)"
                        + " VALUES(?,?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
                area,
                "VN",
                "Test city",
                "Test district");
        String body = "{\"locationIds\":[\"" + area + "\"]}";
        expect(request("PUT", "/api/v1/profiles/me/tutor/teaching-areas", token(u), body), 200);
        var original = jdbc.queryForObject(
                "SELECT created_at FROM tutor_teaching_areas WHERE location_id=?", java.sql.Timestamp.class, area);
        expect(request("PUT", "/api/v1/profiles/me/tutor/teaching-areas", token(u), body), 200);
        assertThat(jdbc.queryForObject(
                        "SELECT created_at FROM tutor_teaching_areas WHERE location_id=?",
                        java.sql.Timestamp.class,
                        area))
                .isEqualTo(original);
    }

    @Test
    void lockedAggregateSerializesConcurrentUpdatesWithoutLosingChanges() throws Exception {
        UUID u = tutor();
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> {
                start.await();
                new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                    var p = profileRepository.lock(u);
                    p.biography("concurrent bio");
                    profileRepository.save(p);
                });
                return true;
            });
            var b = pool.submit(() -> {
                start.await();
                new TransactionTemplate(transactions).executeWithoutResult(tx -> {
                    var p = profileRepository.lock(u);
                    p.rename("Concurrent Name", Instant.now());
                    profileRepository.save(p);
                });
                return true;
            });
            start.countDown();
            assertThat(a.get(15, TimeUnit.SECONDS)).isTrue();
            assertThat(b.get(15, TimeUnit.SECONDS)).isTrue();
            var result = expect(request("GET", "/api/v1/profiles/me", token(u), null), 200);
            assertThat(result.get("bio").asString()).isEqualTo("concurrent bio");
            assertThat(result.get("fullName").asString()).isEqualTo("Concurrent Name");
        } finally {
            pool.shutdownNow();
        }
    }
}
