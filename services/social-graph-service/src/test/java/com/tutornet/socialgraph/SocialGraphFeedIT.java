package com.tutornet.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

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
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
@EnabledIfSystemProperty(named = "feed.jar", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SocialGraphFeedIT {
    private static final String GRAPH_TOPIC = "social-graph.events.v1";
    private static final String POSTS_TOPIC = "social-content.events";
    private static final String ISSUER = "https://social-graph-feed-test.invalid";
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern TOMCAT_PORT = Pattern.compile("Tomcat started on port (\\d+)");
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static RSAKey key;
    private static HttpServer jwks;
    private static final List<Process> processes = new ArrayList<>();
    private static final List<PostgreSQLContainer<?>> extraDatabases = new ArrayList<>();

    @Container
    static final PostgreSQLContainer<?> graphDb = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final PostgreSQLContainer<?> feedDb = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.0"));

    @LocalServerPort
    int graphPort;

    @Autowired
    JdbcTemplate graphJdbc;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        key = new RSAKeyGenerator(2048).keyID("social-graph-feed-test").generate();
        jwks = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwks.createContext("/jwks", exchange -> {
            byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var response = exchange.getResponseBody()) {
                response.write(body);
            }
        });
        jwks.createContext("/internal/v1/users/", exchange -> {
            String[] path = exchange.getRequestURI().getPath().split("/");
            byte[] body = JSON.writeValueAsBytes(
                    Map.of("userId", path[4], "roles", List.of("LEARNER"), "accountEnabled", true, "version", 1));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var response = exchange.getResponseBody()) {
                response.write(body);
            }
        });
        jwks.start();
        registry.add("spring.datasource.url", graphDb::getJdbcUrl);
        registry.add("spring.datasource.username", graphDb::getUsername);
        registry.add("spring.datasource.password", graphDb::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("platform.security.mode", () -> "JWT");
        registry.add("platform.security.jwt-issuer-uri", () -> ISSUER);
        registry.add("platform.security.jwt-jwk-set-uri", SocialGraphFeedIT::jwksUri);
        registry.add("logging.file.name", () -> "target/social-graph-feed-it.log");
    }

    @AfterAll
    static void cleanup() throws InterruptedException {
        for (Process process : processes.reversed()) {
            if (process.isAlive()) {
                process.destroy();
                if (!process.waitFor(5, TimeUnit.SECONDS)) {
                    process.destroyForcibly().waitFor(5, TimeUnit.SECONDS);
                }
            }
        }
        for (var database : extraDatabases.reversed()) database.stop();
        if (jwks != null) jwks.stop(0);
    }

    @Test
    void followEventsChangeRealFeedRankingAndReplayDoesNotRestoreRemovedFollow() throws Exception {
        int feedPort = startFeed();
        boolean allServices = System.getProperty("social-content.jar") != null;
        assertThat(System.getProperty("profile.jar") != null).isEqualTo(allServices);
        int contentPort = allServices ? startService("social-content", database()) : 0;
        int profilePort = allServices
                ? startService(
                        "profile",
                        database(),
                        "--identity.base-url=" + fixtureBase(),
                        "--identity.client-id=profile-integration",
                        "--identity.client-secret=local-test-credential",
                        "--profile.storage.endpoint=http://127.0.0.1:1",
                        "--profile.storage.access-key=integration-key",
                        "--profile.storage.secret-key=integration-secret",
                        "--management.health.redis.enabled=false")
                : 0;
        String tokenA = token(A.toString(), null);
        String tokenB = token(B.toString(), null);
        String messaging = token("messaging-service", "social-graph.connection.read");
        String followB = "/api/v1/me/following/" + B;
        String connections = "/internal/api/v1/connections/" + B + "/" + A;
        Map<String, Object> broker = Map.of("bootstrap.servers", kafka.getBootstrapServers());

        try (var producer = new KafkaProducer<>(broker, new StringSerializer(), new StringSerializer());
                var admin = Admin.create(broker)) {
            String post = null;
            if (allServices) {
                post = createPost(contentPort, tokenB, "Initial lesson");
                Instant next = Instant.now().truncatedTo(ChronoUnit.SECONDS).plusSeconds(2);
                await().atMost(Duration.ofSeconds(5)).until(() -> !Instant.now().isBefore(next));
                createPost(contentPort, token(C.toString(), null), "Newer lesson");
                verifyPostAndProfile(producer, feedPort, contentPort, profilePort, post, tokenA, tokenB);
            } else {
                seedPost(producer, B, "2026-10-01T00:00:00Z");
                seedPost(producer, C, "2026-10-02T00:00:00Z");
            }
            assertRanking(feedPort, tokenA, C, B, false);

            expect(graphPort, "PUT", followB, null, 401);
            expect(graphPort, "PUT", followB, token("not-a-user-uuid", null), 401);
            expect(graphPort, "PUT", "/api/v1/me/following/not-a-uuid", tokenA, 400);
            assertThat(expect(graphPort, "PUT", "/api/v1/me/following/" + A, tokenA, 400)
                            .path("code")
                            .asText())
                    .isEqualTo("SELF_FOLLOW_NOT_ALLOWED");
            expect(graphPort, "GET", connections, null, 401);
            expect(graphPort, "GET", connections, tokenA, 403);
            assertThat(expect(graphPort, "GET", connections, messaging, 200)
                            .path("connected")
                            .asBoolean())
                    .isFalse();

            assertCommand("PUT", followB, tokenA, true, false);
            assertRanking(feedPort, tokenA, B, C, true);
            assertCommand("PUT", followB, tokenA, false, false);
            assertCommand("PUT", "/api/v1/me/following/" + A, tokenB, true, true);
            assertThat(expect(graphPort, "GET", connections, messaging, 200)
                            .path("connected")
                            .asBoolean())
                    .isTrue();

            assertCommand("DELETE", followB, tokenA, true, false);
            assertRanking(feedPort, tokenA, C, B, false);
            assertCommand("DELETE", followB, tokenA, false, false);
            assertThat(expect(graphPort, "GET", connections, messaging, 200)
                            .path("connected")
                            .asBoolean())
                    .isFalse();

            String edgeKey = A + ":" + B;
            String original = graphJdbc.queryForObject("""
                    SELECT payload FROM platform_outbox_event
                    WHERE message_key = ? AND event_type = 'social-graph.follow.created.v1'
                    """, String.class, edgeKey);
            JsonNode event = JSON.readTree(original);
            assertThat(event.path("eventVersion").asInt()).isEqualTo(1);
            assertThat(event.path("payload").path("followerUserId").asText()).isEqualTo(A.toString());
            assertThat(event.path("payload").path("followedUserId").asText()).isEqualTo(B.toString());
            assertThat(Instant.parse(event.path("payload").path("followedAt").asText()))
                    .isNotNull();

            var replay = producer.send(new ProducerRecord<>(GRAPH_TOPIC, edgeKey, original))
                    .get(15, TimeUnit.SECONDS);
            var partition = new TopicPartition(GRAPH_TOPIC, replay.partition());
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                var offsets = admin.listConsumerGroupOffsets("feed-service-projection")
                        .partitionsToOffsetAndMetadata()
                        .get(5, TimeUnit.SECONDS);
                assertThat(offsets.get(partition)).isNotNull();
                assertThat(offsets.get(partition).offset()).isGreaterThan(replay.offset());
            });
            assertRanking(feedPort, tokenA, C, B, false);
            if (allServices) {
                request(contentPort, "DELETE", "/api/v1/posts/" + post, tokenB, null, 204);
                assertAbsent(feedPort, tokenA, post);
            }
        }
    }

    private static int startFeed() throws Exception {
        return startService("feed", feedDb);
    }

    private static PostgreSQLContainer<?> database() {
        var database = new PostgreSQLContainer<>("postgres:18-alpine");
        extraDatabases.add(database);
        database.start();
        return database;
    }

    private static int startService(String service, PostgreSQLContainer<?> database, String... extra) throws Exception {
        Path log = Path.of("target", service + "-integration-process.log").toAbsolutePath();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        List<String> args = new ArrayList<>(List.of(
                java,
                "-Xmx384m",
                "-XX:ActiveProcessorCount=2",
                "-jar",
                Path.of(System.getProperty(service + ".jar")).toAbsolutePath().toString(),
                "--server.port=0",
                "--spring.application.name=" + service + "-service",
                "--spring.datasource.url=" + database.getJdbcUrl(),
                "--spring.datasource.username=" + database.getUsername(),
                "--spring.datasource.password=" + database.getPassword(),
                "--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers(),
                "--platform.security.mode=JWT",
                "--platform.security.jwt-issuer-uri=" + ISSUER,
                "--platform.security.jwt-jwk-set-uri=" + jwksUri(),
                "--platform.security.jwt-audience=tutornet-api",
                "--identity.issuer=" + ISSUER,
                "--identity.jwks-uri=" + jwksUri(),
                "--identity.audience=tutornet-api",
                "--logging.file.name=" + log.resolveSibling(service + "-integration-application.log")));
        args.addAll(List.of(extra));
        Process process = new ProcessBuilder(args)
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        processes.add(process);
        int port = await().atMost(Duration.ofSeconds(150))
                .until(
                        () -> {
                            if (!process.isAlive()) throw new IllegalStateException(service + " exited; see " + log);
                            try (var lines = Files.lines(log, StandardCharsets.UTF_8)) {
                                return lines.map(TOMCAT_PORT::matcher)
                                        .filter(matcher -> matcher.find())
                                        .mapToInt(matcher -> Integer.parseInt(matcher.group(1)))
                                        .findFirst()
                                        .orElse(0);
                            }
                        },
                        portNumber -> portNumber > 0);
        await().atMost(Duration.ofSeconds(150)).untilAsserted(() -> {
            if (!process.isAlive()) throw new IllegalStateException(service + " exited; see " + log);
            assertThat(expect(port, "GET", "/actuator/health", null, 200)
                            .path("status")
                            .asText())
                    .isEqualTo("UP");
        });
        return port;
    }

    private void assertCommand(String method, String path, String jwt, boolean changed, boolean connected)
            throws Exception {
        JsonNode body = expect(graphPort, method, path, jwt, 200);
        assertThat(body.path("changed").asBoolean()).isEqualTo(changed);
        assertThat(body.path("connected").asBoolean()).isEqualTo(connected);
    }

    private static void assertRanking(int port, String jwt, UUID first, UUID second, boolean firstFollowed) {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var items = expect(port, "GET", "/api/v1/feed", jwt, 200).path("items");
            assertThat(items.size()).isEqualTo(2);
            assertThat(items.get(0).path("authorUserId").asText()).isEqualTo(first.toString());
            assertThat(items.get(0).path("followedAuthor").asBoolean()).isEqualTo(firstFollowed);
            assertThat(items.get(1).path("authorUserId").asText()).isEqualTo(second.toString());
            assertThat(items.get(1).path("followedAuthor").asBoolean()).isFalse();
        });
    }

    private static void seedPost(KafkaProducer<String, String> producer, UUID author, String date) throws Exception {
        String post = UUID.randomUUID().toString();
        String event = JSON.writeValueAsString(Map.of(
                "eventId",
                UUID.randomUUID().toString(),
                "eventType",
                "social-content.post.created.v1",
                "eventVersion",
                1,
                "occurredAt",
                date,
                "payload",
                Map.of("postId", post, "authorUserId", author.toString(), "status", "ACTIVE")));
        producer.send(new ProducerRecord<>(POSTS_TOPIC, post, event)).get(15, TimeUnit.SECONDS);
    }

    private static String createPost(int port, String jwt, String content) throws Exception {
        String id = request(
                        port, "POST", "/api/v1/posts", jwt, JSON.writeValueAsString(Map.of("content", content)), 201)
                .path("id")
                .asText();
        UUID.fromString(id);
        return id;
    }

    private static void verifyPostAndProfile(
            KafkaProducer<String, String> producer,
            int feedPort,
            int contentPort,
            int profilePort,
            String post,
            String viewer,
            String owner)
            throws Exception {
        String path = "/api/v1/posts/" + post;
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> assertThat(
                        feedCard(feedPort, viewer, post).path("contentPreview").asText())
                .isEqualTo("Initial lesson"));
        expect(contentPort, "PUT", path + "/like", viewer, 200);
        request(contentPort, "POST", path + "/comments", viewer, "{\"content\":\"Thanks\"}", 201);
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> {
            JsonNode card = feedCard(feedPort, viewer, post);
            assertThat(card.path("likeCount").asInt()).isEqualTo(1);
            assertThat(card.path("commentCount").asInt()).isEqualTo(1);
        });

        String admin = token(UUID.randomUUID().toString(), null, "ADMIN");
        expect(contentPort, "POST", path + "/moderation/hide", admin, 200);
        assertAbsent(feedPort, viewer, post);
        expect(contentPort, "POST", path + "/moderation/restore", admin, 200);
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> assertThat(
                        feedCard(feedPort, viewer, post).path("contentPreview").asText())
                .isEqualTo("Initial lesson"));

        // Identity is outside the four-service boundary. Use its provisioning contract as a fixture.
        String created = JSON.writeValueAsString(Map.of(
                "eventId",
                UUID.randomUUID().toString(),
                "eventType",
                "identity.user.created",
                "eventVersion",
                1,
                "occurredAt",
                Instant.now().toString(),
                "producer",
                "identity-service",
                "payload",
                Map.of("userId", B.toString())));
        producer.send(new ProducerRecord<>("identity.user-events.v1", B.toString(), created))
                .get(15, TimeUnit.SECONDS);
        String me = "/api/v1/profiles/me";
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> assertThat(expect(profilePort, "GET", me, owner, 200)
                        .path("onboardingStatus")
                        .asText())
                .isEqualTo("PENDING"));
        request(profilePort, "PATCH", me, owner, "{\"fullName\":\"TutorNET Author\"}", 200);
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> assertThat(
                        feedCard(feedPort, viewer, post).path("authorName").asText())
                .isEqualTo("TutorNET Author"));

        request(contentPort, "PUT", path, owner, "{\"content\":\"Updated lesson\"}", 200);
        await().atMost(Duration.ofSeconds(35)).untilAsserted(() -> {
            JsonNode card = feedCard(feedPort, viewer, post);
            assertThat(card.path("contentPreview").asText()).isEqualTo("Updated lesson");
            assertThat(card.path("authorName").asText()).isEqualTo("TutorNET Author");
        });
    }

    private static void assertAbsent(int port, String viewer, String post) {
        await().atMost(Duration.ofSeconds(35))
                .untilAsserted(() ->
                        assertThat(feedCard(port, viewer, post).isMissingNode()).isTrue());
    }

    private static JsonNode feedCard(int port, String viewer, String post) throws Exception {
        for (JsonNode item : expect(port, "GET", "/api/v1/feed", viewer, 200).path("items")) {
            if (post.equals(item.path("sourceId").asText())) return item.path("payload");
        }
        return JSON.missingNode();
    }

    private static String jwksUri() {
        return fixtureBase() + "/jwks";
    }

    private static String fixtureBase() {
        return "http://127.0.0.1:" + jwks.getAddress().getPort();
    }

    private static JsonNode expect(int port, String method, String path, String jwt, int status) throws Exception {
        return request(port, method, path, jwt, null, status);
    }

    private static JsonNode request(int port, String method, String path, String jwt, String body, int status)
            throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) {
            builder.header(
                    "Content-Type", method.equals("PATCH") ? "application/merge-patch+json" : "application/json");
        }
        if (jwt != null) builder.header("Authorization", "Bearer " + jwt);
        HttpResponse<String> response;
        try {
            response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (java.io.IOException ex) {
            throw new AssertionError("HTTP unavailable for " + path, ex);
        }
        assertThat(response.statusCode())
                .as("%s %s: %s", method, path, response.body())
                .isEqualTo(status);
        return JSON.readTree(response.body());
    }

    private static String token(String subject, String scope) throws Exception {
        return token(subject, scope, "LEARNER");
    }

    private static String token(String subject, String scope, String role) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("tutornet-api")
                .subject(subject)
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .claim("roles", List.of(role))
                .claim("sid", UUID.randomUUID().toString())
                .claim("auth_version", 1);
        if (scope != null) claims.claim("scope", scope);
        var jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID(key.getKeyID())
                        .build(),
                claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
