package com.tutornet.socialcontent;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxPublisherJob;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** FR-13, AC-11/13/14/15: real HTTP, signed JWT and service-owned PostgreSQL. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SocialContentAcceptanceIT.S3MockObjectStorageTestConfiguration.class)
class SocialContentAcceptanceIT {
    @Container
    static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.0");

    @Container
    static final GenericContainer<?> S3MOCK = new GenericContainer<>(
                    "adobe/s3mock@sha256:ab01a6946750f451ca215a47e91030695b260e4003b8a5a6201d25029b8fca92")
            .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "social-content")
            .withExposedPorts(9090)
            .waitingFor(Wait.forListeningPort());

    static final ObjectMapper JSON = new ObjectMapper();
    static final RSAKey KEY;
    static final HttpServer JWKS;
    static final UUID OWNER = UUID.randomUUID();
    static final UUID OTHER = UUID.randomUUID();

    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("acceptance").generate();
            JWKS = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            JWKS.createContext("/jwks", exchange -> {
                byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            JWKS.start();
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", DB::getJdbcUrl);
        r.add("spring.datasource.username", DB::getUsername);
        r.add("spring.datasource.password", DB::getPassword);
        r.add("spring.application.name", () -> "social-content-service");
        r.add("platform.security.mode", () -> "JWT");
        r.add("platform.security.jwt-issuer-uri", () -> "https://identity.test");
        r.add(
                "platform.security.jwt-jwk-set-uri",
                () -> "http://127.0.0.1:" + JWKS.getAddress().getPort() + "/jwks");
        r.add("platform.security.jwt-audience", () -> "tutornet");
        r.add("platform.messaging.kafka.enabled", () -> "true");
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        r.add("platform.messaging.outbox.poll-interval", () -> "3600000");
        r.add("social-content.storage.enabled", () -> "true");
        r.add("social-content.storage.bucket", () -> "social-content");
        r.add("social-content.storage.region", () -> "us-east-1");
        r.add("platform.messaging.outbox.enabled", () -> "true");
        r.add("logging.file.name", () -> "target/acceptance.log");
    }

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @Autowired
    OutboxPublisherJob publisher;

    @Autowired
    com.tutornet.socialcontent.platform.persistence.outbox.OutboxPersistenceService outboxState;

    final HttpClient http =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @AfterAll
    static void stopJwks() {
        JWKS.stop(0);
    }

    @BeforeEach
    void reset() throws Exception {
        jdbc.execute("TRUNCATE posts, platform_outbox_event, moderation_audit CASCADE");
        var client = S3Client.builder()
                .endpointOverride(URI.create("http://" + S3MOCK.getHost() + ":" + S3MOCK.getMappedPort(9090)))
                .region(Region.US_EAST_1)
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create("acceptance", "acceptance-secret")))
                .serviceConfiguration(
                        S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        client.headBucket(HeadBucketRequest.builder().bucket("social-content").build());
    }

    @Test
    void postCommentLikeAndModerationLifecycle() throws Exception {
        String owner = token(OWNER, "LEARNER");
        String admin = token(OTHER, "ADMIN");
        String id = create(owner);
        expect("GET", "/posts/" + id, null, null, 200);
        expect("PUT", "/posts/" + id, owner, "{\"content\":\"edited\"}", 200);
        String comment = JSON.readTree(
                        expect("POST", "/posts/" + id + "/comments", owner, "{\"content\":\"hello\"}", 201))
                .get("id")
                .asText();
        expect("PUT", "/comments/" + comment, owner, "{\"content\":\"changed\"}", 200);
        assertThat(JSON.readTree(expect("POST", "/posts/" + id + "/like", owner, null, 200))
                        .get("liked")
                        .asBoolean())
                .isTrue();
        assertThat(JSON.readTree(expect("POST", "/posts/" + id + "/like", owner, null, 200))
                        .get("liked")
                        .asBoolean())
                .isFalse();
        expect("POST", "/comments/" + comment + "/moderation/hide", admin, null, 200);
        assertThat(JSON.readTree(expect("GET", "/posts/" + id + "/comments", null, null, 200))
                        .get("totalElements")
                        .asLong())
                .isZero();
        expect("POST", "/comments/" + comment + "/moderation/restore", admin, null, 200);
        expect("POST", "/posts/" + id + "/moderation/hide", admin, null, 200);
        assertThat(JSON.readTree(expect("GET", "/moderation/posts", admin, null, 200))
                        .get("totalElements")
                        .asLong())
                .isEqualTo(1);
        expect("GET", "/moderation/posts", owner, null, 403);
        expect("GET", "/posts/" + id, null, null, 404);
        expect("POST", "/posts/" + id + "/like", owner, null, 404);
        expect("POST", "/posts/" + id + "/comments", owner, "{\"content\":\"no\"}", 404);
        expect("POST", "/posts/" + id + "/moderation/restore", admin, null, 200);
        expect("DELETE", "/posts/" + id, owner, null, 204);
        assertThat(count("posts")).isZero();
        assertThat(count("comments")).isZero();
        assertThat(count("post_likes")).isZero();
        assertThat(count("platform_outbox_event")).isEqualTo(10);
        assertThat(count("moderation_audit")).isEqualTo(4);
        String payload = jdbc.queryForObject(
                "SELECT payload FROM platform_outbox_event WHERE event_type = 'social-content.post.deleted.v1'",
                String.class);
        assertThat(JSON.readTree(payload).path("payload").path("status").asText())
                .isEqualTo("DELETED");
    }

    @Test
    void rejectedRequestsDoNotMutateDataOrOutbox() throws Exception {
        String owner = token(OWNER, "TUTOR");
        String other = token(OTHER, "LEARNER");
        String id = create(owner);
        expect("POST", "/posts", null, "{\"content\":\"no\"}", 401);
        expect("POST", "/posts", token(OTHER, "ADMIN"), "{\"content\":\"no\"}", 403);
        expect("PUT", "/posts/" + id, other, "{\"content\":\"hijack\"}", 403);
        expect("DELETE", "/posts/" + id, other, null, 403);
        expect("POST", "/posts/" + id + "/moderation/hide", owner, null, 403);
        expect("POST", "/posts", owner, "{\"content\":\" \"}", 400);
        expect("GET", "/posts?page=-1", null, null, 400);
        expect("GET", "/posts?size=101", null, null, 400);
        assertThat(count("posts")).isEqualTo(1);
        assertThat(count("platform_outbox_event")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT content FROM posts", String.class))
                .isEqualTo("original");
    }

    @Test
    void hiddenPostPreferenceIsPrivateAndIdempotent() throws Exception {
        String owner = token(OWNER, "LEARNER");
        String viewer = token(OTHER, "TUTOR");
        String id = create(owner);
        String preference = "/posts/" + id + "/hidden";

        expect("PUT", preference, viewer, null, 204);
        expect("PUT", preference, viewer, null, 204);
        expect("DELETE", preference + "?actorId=" + OTHER, owner, null, 204);
        assertThat(JSON.readTree(expect("GET", "/posts/hidden?actorId=" + OTHER, owner, null, 200)))
                .isEqualTo(JSON.readTree("{\"postIds\":[]}"));
        assertThat(JSON.readTree(expect("GET", "/posts/hidden", viewer, null, 200)))
                .isEqualTo(JSON.readTree("{\"postIds\":[\"" + id + "\"]}"));
        assertThat(count("post_visibility_hides")).isEqualTo(1);
        assertThat(JSON.readTree(expect("GET", "/posts/" + id, owner, null, 200))
                        .path("status")
                        .asText())
                .isEqualTo("ACTIVE");
        assertThat(count("platform_outbox_event")).isEqualTo(1);

        expect("DELETE", preference, viewer, null, 204);
        expect("DELETE", preference, viewer, null, 204);
        assertThat(JSON.readTree(expect("GET", "/posts/hidden", viewer, null, 200)))
                .isEqualTo(JSON.readTree("{\"postIds\":[]}"));
        assertThat(count("post_visibility_hides")).isZero();
    }

    @Test
    void hiddenPostPreferenceRequiresAnAuthenticatedLearnerOrTutor() throws Exception {
        String id = create(token(OWNER, "LEARNER"));
        String preference = "/posts/" + id + "/hidden";
        String admin = token(OTHER, "ADMIN");
        expect("GET", "/posts/hidden", null, null, 401);
        expect("PUT", preference, null, null, 401);
        expect("DELETE", preference, null, null, 401);
        expect("GET", "/posts/hidden", admin, null, 403);
        expect("PUT", preference, admin, null, 403);
        expect("DELETE", preference, admin, null, 403);
        assertThat(count("post_visibility_hides")).isZero();
    }

    @Test
    void deletingPostClearsPreferencesAndUnhideRemainsIdempotent() throws Exception {
        String owner = token(OWNER, "LEARNER");
        String viewer = token(OTHER, "TUTOR");
        String id = create(owner);
        String preference = "/posts/" + id + "/hidden";
        String admin = token(OTHER, "ADMIN");

        expect("POST", "/posts/" + id + "/moderation/hide", admin, null, 200);
        expect("PUT", preference, viewer, null, 404);
        expect("DELETE", preference, viewer, null, 204);
        expect("POST", "/posts/" + id + "/moderation/restore", admin, null, 200);
        expect("PUT", preference, viewer, null, 204);
        expect("DELETE", "/posts/" + id, viewer, null, 403);
        expect("DELETE", "/posts/" + id, owner, null, 204);
        assertThat(count("post_visibility_hides")).isZero();
        expect("PUT", preference, viewer, null, 404);
        expect("DELETE", preference, viewer, null, 204);
    }

    @Test
    void failedBusinessTransactionRollsBackPostAndEvent() throws Exception {
        jdbc.execute(
                "CREATE OR REPLACE FUNCTION reject_outbox() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected failure'; END $$");
        jdbc.execute(
                "CREATE TRIGGER reject_outbox BEFORE INSERT ON platform_outbox_event FOR EACH ROW EXECUTE FUNCTION reject_outbox()");
        try {
            expect("POST", "/posts", token(OWNER, "LEARNER"), "{\"content\":\"rollback\"}", 500);
        } finally {
            jdbc.execute("DROP TRIGGER reject_outbox ON platform_outbox_event");
            jdbc.execute("DROP FUNCTION reject_outbox()");
        }
        assertThat(count("posts")).isZero();
        assertThat(count("platform_outbox_event")).isZero();
    }

    @Test
    void postEventReachesRealKafkaWithStableEnvelope() throws Exception {
        String id = create(token(OWNER, "LEARNER"));
        var config = new java.util.Properties();
        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        config.put(ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString());
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        publisher.publishBatch();
        assertThat(jdbc.queryForObject("SELECT status FROM platform_outbox_event", String.class))
                .isEqualTo("PUBLISHED");
        try (var consumer = new KafkaConsumer<String, String>(config)) {
            consumer.subscribe(List.of("social-content.events"));
            JsonNode event = null;
            long end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (event == null && System.nanoTime() < end) {
                for (var record : consumer.poll(Duration.ofSeconds(1)))
                    if (id.equals(record.key())) event = JSON.readTree(record.value());
            }
            assertThat(event).isNotNull();
            assertThat(event.path("eventId").asText()).isNotBlank();
            assertThat(event.path("eventType").asText()).isEqualTo("social-content.post.created.v1");
            assertThat(event.path("payload").path("postId").asText()).isEqualTo(id);
            assertThat(event.path("payload").path("createdAt").isTextual()).isTrue();
        }
    }

    @Test
    void imageUploadsAttachesAndReadsThroughRealS3Mock() throws Exception {
        String owner = token(OWNER, "LEARNER");
        var upload = JSON.readTree(expect(
                "POST", "/images/upload-url", owner, "{\"contentType\":\"image/png\",\"contentLength\":8}", 200));
        String key = upload.get("objectKey").asText();
        expect(
                "POST",
                "/posts",
                owner,
                JSON.writeValueAsString(java.util.Map.of("content", "missing", "imageObjectKey", key)),
                400);
        byte[] image = new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
        var put = http.send(
                HttpRequest.newBuilder(URI.create(upload.get("url").asText()))
                        .header("Content-Type", "image/png")
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(image))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(put.statusCode()).isEqualTo(200);
        String id = JSON.readTree(expect(
                        "POST",
                        "/posts",
                        owner,
                        JSON.writeValueAsString(java.util.Map.of("content", "image", "imageObjectKey", key)),
                        201))
                .get("id")
                .asText();
        expect(
                "POST",
                "/posts",
                token(OTHER, "TUTOR"),
                JSON.writeValueAsString(java.util.Map.of("content", "stolen", "imageObjectKey", key)),
                400);
        String url = JSON.readTree(expect("GET", "/posts/" + id + "/image-url", null, null, 200))
                .get("url")
                .asText();
        var downloaded = http.send(
                HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(downloaded.statusCode()).isEqualTo(200);
        assertThat(downloaded.body()).isEqualTo(image);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class S3MockObjectStorageTestConfiguration {
        @Bean
        @Primary
        S3Client s3MockClient() {
            return S3Client.builder()
                    .endpointOverride(URI.create("http://" + S3MOCK.getHost() + ":" + S3MOCK.getMappedPort(9090)))
                    .region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create("acceptance", "acceptance-secret")))
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .build())
                    .build();
        }

        @Bean
        @Primary
        S3Presigner s3MockPresigner() {
            return S3Presigner.builder()
                    .endpointOverride(URI.create("http://" + S3MOCK.getHost() + ":" + S3MOCK.getMappedPort(9090)))
                    .region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create("acceptance", "acceptance-secret")))
                    .serviceConfiguration(S3Configuration.builder()
                            .pathStyleAccessEnabled(true)
                            .build())
                    .build();
        }
    }

    @Test
    void repeatedDesiredLikeStateDoesNotToggleOrDuplicate() throws Exception {
        String owner = token(OWNER, "LEARNER");
        String id = create(owner);
        for (int i = 0; i < 3; i++) expect("PUT", "/posts/" + id + "/like", owner, null, 200);
        assertThat(count("post_likes")).isEqualTo(1);
        for (int i = 0; i < 3; i++) expect("DELETE", "/posts/" + id + "/like", owner, null, 200);
        assertThat(count("post_likes")).isZero();
    }

    @Test
    void fiftyConcurrentUsersPreservePostAndEventCounts() throws Exception {
        try (var pool = Executors.newFixedThreadPool(50)) {
            var tasks = java.util.stream.IntStream.range(0, 50)
                    .mapToObj(i -> (java.util.concurrent.Callable<String>) () -> {
                        String actor = token(UUID.randomUUID(), "LEARNER");
                        String id = create(actor);
                        for (int read = 0; read < 5; read++) expect("GET", "/posts/" + id, actor, null, 200);
                        expect("POST", "/posts/" + id + "/comments", actor, "{\"content\":\"load comment\"}", 201);
                        expect("PUT", "/posts/" + id + "/like", actor, null, 200);
                        return id;
                    })
                    .toList();
            for (var result : pool.invokeAll(tasks)) assertThat(result.get()).isNotBlank();
        }
        assertThat(count("posts")).isEqualTo(50);
        assertThat(count("comments")).isEqualTo(50);
        assertThat(count("post_likes")).isEqualTo(50);
        assertThat(jdbc.queryForList("SELECT event_type FROM platform_outbox_event", String.class))
                .hasSize(150)
                .filteredOn("social-content.post.engagement-updated.v1"::equals)
                .hasSize(100);
    }

    @Test
    void retryRetainsEventIdentityAndFencesStaleClaim() throws Exception {
        create(token(OWNER, "LEARNER"));
        String original = jdbc.queryForObject("SELECT payload FROM platform_outbox_event", String.class);
        var claimed = outboxState.claimBatch(1, Duration.ofSeconds(30)).getFirst();
        assertThat(outboxState.markPublished(claimed.getId(), UUID.randomUUID()))
                .isFalse();
        assertThat(outboxState.markFailed(claimed.getId(), claimed.getClaimToken(), "injected delivery failure", 5))
                .isTrue();
        jdbc.update("UPDATE platform_outbox_event SET next_attempt_at = now() - interval '1 second'");
        publisher.publishBatch();
        assertThat(jdbc.queryForObject("SELECT status FROM platform_outbox_event", String.class))
                .isEqualTo("PUBLISHED");
        assertThat(jdbc.queryForObject("SELECT attempts FROM platform_outbox_event", Integer.class))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT payload FROM platform_outbox_event", String.class))
                .isEqualTo(original);
        assertThat(outboxState.markPublished(claimed.getId(), claimed.getClaimToken()))
                .isFalse();
    }

    @Test
    void concurrentEditAndHideCannotRestoreHiddenPost() throws Exception {
        String owner = token(OWNER, "LEARNER");
        String admin = token(OTHER, "ADMIN");
        String id = create(owner);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var edit = pool.submit(() -> {
                var response = send("PUT", "/posts/" + id, owner, "{\"content\":\"racing edit\"}");
                assertThat(response.statusCode()).isIn(200, 409);
                return response.statusCode();
            });
            var hide = pool.submit(() -> expect("POST", "/posts/" + id + "/moderation/hide", admin, null, 200));
            edit.get();
            hide.get();
        }
        assertThat(jdbc.queryForObject("SELECT status FROM posts", String.class))
                .isEqualTo("HIDDEN");
        expect("GET", "/posts/" + id, null, null, 404);
    }

    @Test
    void commentOwnershipAndDeletionAreEnforcedWithoutSideEffects() throws Exception {
        String owner = token(OWNER, "TUTOR");
        String other = token(OTHER, "LEARNER");
        String id = create(owner);
        String comment = JSON.readTree(
                        expect("POST", "/posts/" + id + "/comments", owner, "{\"content\":\"owned\"}", 201))
                .get("id")
                .asText();
        expect("PUT", "/comments/" + comment, other, "{\"content\":\"stolen\"}", 403);
        expect("DELETE", "/comments/" + comment, other, null, 403);
        expect("POST", "/comments/" + comment + "/moderation/hide", other, null, 403);
        expect("POST", "/posts/" + id + "/comments", owner, "{\"content\":\" \"}", 400);
        expect("POST", "/posts", "invalid.jwt.value", "{\"content\":\"invalid token\"}", 401);
        assertThat(jdbc.queryForObject("SELECT content FROM comments", String.class))
                .isEqualTo("owned");
        assertThat(count("moderation_audit")).isZero();
        assertThat(jdbc.queryForList("SELECT event_type FROM platform_outbox_event", String.class))
                .containsExactlyInAnyOrder(
                        "social-content.post.created.v1", "social-content.post.engagement-updated.v1");
        expect("DELETE", "/comments/" + comment, owner, null, 204);
        expect("DELETE", "/comments/" + comment, owner, null, 404);
        assertThat(count("comments")).isZero();
    }

    String create(String token) throws Exception {
        return JSON.readTree(expect("POST", "/posts", token, "{\"content\":\"original\"}", 201))
                .get("id")
                .asText();
    }

    long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }

    String expect(String method, String path, String token, String body, int status) throws Exception {
        var response = send(method, path, token, body);
        assertThat(response.statusCode())
                .as(method + " " + path + ": " + response.body())
                .isEqualTo(status);
        return response.body();
    }

    HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(30));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.header("Content-Type", "application/json");
        var response = http.send(
                request.method(
                                method,
                                body == null
                                        ? HttpRequest.BodyPublishers.noBody()
                                        : HttpRequest.BodyPublishers.ofString(body))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        return response;
    }

    static String token(UUID user, String role) throws Exception {
        var now = Instant.now();
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(KEY.getKeyID())
                        .type(new JOSEObjectType("at+jwt"))
                        .build(),
                new JWTClaimsSet.Builder()
                        .issuer("https://identity.test")
                        .audience("tutornet")
                        .subject(user.toString())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plusSeconds(600)))
                        .claim("sid", UUID.randomUUID().toString())
                        .claim("auth_version", 1)
                        .claim("roles", List.of(role))
                        .build());
        jwt.sign(new RSASSASigner(KEY));
        return jwt.serialize();
    }
}
