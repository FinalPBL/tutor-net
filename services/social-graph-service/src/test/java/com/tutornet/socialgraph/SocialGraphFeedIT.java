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
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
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
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static RSAKey key;
    private static HttpServer jwks;
    private static Process feed;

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
        if (feed != null && feed.isAlive()) {
            feed.destroy();
            if (!feed.waitFor(10, TimeUnit.SECONDS)) feed.destroyForcibly();
        }
        if (jwks != null) jwks.stop(0);
    }

    @Test
    void followEventsChangeRealFeedRankingAndReplayDoesNotRestoreRemovedFollow() throws Exception {
        int feedPort = startFeed();
        String tokenA = token(A.toString(), null);
        String tokenB = token(B.toString(), null);
        String messaging = token("messaging-service", "social-graph.connection.read");
        String followB = "/api/v1/me/following/" + B;
        String connections = "/internal/api/v1/connections/" + B + "/" + A;
        Map<String, Object> broker = Map.of("bootstrap.servers", kafka.getBootstrapServers());

        try (var producer = new KafkaProducer<>(broker, new StringSerializer(), new StringSerializer());
                var admin = Admin.create(broker)) {
            seedPost(producer, B, "2026-10-01T00:00:00Z");
            seedPost(producer, C, "2026-10-02T00:00:00Z");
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
        }
    }

    private static int startFeed() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        Path log = Path.of("target", "feed-integration-process.log").toAbsolutePath();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        feed = new ProcessBuilder(
                        java,
                        "-jar",
                        Path.of(System.getProperty("feed.jar")).toAbsolutePath().toString(),
                        "--server.port=" + port,
                        "--spring.application.name=feed-service",
                        "--spring.datasource.url=" + feedDb.getJdbcUrl(),
                        "--spring.datasource.username=" + feedDb.getUsername(),
                        "--spring.datasource.password=" + feedDb.getPassword(),
                        "--spring.kafka.bootstrap-servers=" + kafka.getBootstrapServers(),
                        "--platform.security.mode=JWT",
                        "--platform.security.jwt-issuer-uri=" + ISSUER,
                        "--platform.security.jwt-jwk-set-uri=" + jwksUri(),
                        "--platform.security.jwt-audience=tutornet-api",
                        "--logging.file.name=" + log.resolveSibling("feed-integration-application.log"))
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        await().atMost(Duration.ofSeconds(75)).untilAsserted(() -> {
            assertThat(feed.isAlive()).as("Feed process; see %s", log).isTrue();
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

    private static String jwksUri() {
        return "http://127.0.0.1:" + jwks.getAddress().getPort() + "/jwks";
    }

    private static JsonNode expect(int port, String method, String path, String jwt, int status) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(3))
                .method(method, HttpRequest.BodyPublishers.noBody());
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
        var claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience("tutornet-api")
                .subject(subject)
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .claim("roles", List.of("LEARNER"));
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
