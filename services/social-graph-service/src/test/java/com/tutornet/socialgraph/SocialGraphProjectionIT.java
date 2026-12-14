package com.tutornet.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialgraph.adapter.out.graph.Neo4jSocialGraphProjectionAdapter;
import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.application.port.out.SocialGraphEventPublisher;
import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        properties = {
            "platform.messaging.outbox.enabled=true",
            "platform.messaging.inbox.enabled=true",
            "platform.messaging.kafka.enabled=true",
            "social-graph.neo4j.enabled=true",
            "spring.datasource.hikari.maximum-pool-size=2",
            "spring.datasource.hikari.minimum-idle=0",
            "spring.kafka.consumer.group-id=social-graph-projection-it",
            "platform.messaging.outbox.poll-interval=60000"
        })
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
@Import(SocialGraphProjectionIT.ProjectionTestConfiguration.class)
class SocialGraphProjectionIT {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B = UUID.fromString("80000000-0000-0000-0000-000000000002");
    private static final String PASSWORD = "test-password";
    private static final String TOPIC = "social-graph.events.v1";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.0"));

    @Container
    static final GenericContainer<?> neo4j = new GenericContainer<>(DockerImageName.parse("neo4j:5.26-community"))
            .withEnv("NEO4J_AUTH", "neo4j/" + PASSWORD)
            .withExposedPorts(7474)
            .waitingFor(Wait.forHttp("/").forPort(7474).forStatusCode(200))
            .withStartupTimeout(Duration.ofMinutes(2));

    @Autowired
    FollowServicePort follows;

    @Autowired
    ApplySocialGraphProjectionPort projection;

    @Autowired
    BlockingProjection blockingProjection;

    @Autowired
    KafkaTemplate<Object, Object> kafkaTemplate;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add(
                "social-graph.neo4j.endpoint",
                () -> "http://" + neo4j.getHost() + ":" + neo4j.getMappedPort(7474));
        registry.add("social-graph.neo4j.database", () -> "neo4j");
        registry.add("social-graph.neo4j.username", () -> "neo4j");
        registry.add("social-graph.neo4j.password", () -> PASSWORD);
    }

    @BeforeAll
    static void createNeo4jConstraints() throws Exception {
        neo4jQuery("CREATE CONSTRAINT social_graph_user_id IF NOT EXISTS FOR (u:User) REQUIRE u.userId IS UNIQUE");
        neo4jQuery(
                "CREATE CONSTRAINT social_graph_projection_fence_key IF NOT EXISTS "
                        + "FOR (f:SocialGraphProjectionFence) REQUIRE f.edgeKey IS UNIQUE");
        awaitNeo4jConstraints();
    }

    @BeforeEach
    void reset() throws Exception {
        jdbc.execute("TRUNCATE follows, connections, social_graph_edge_revision, platform_outbox_event, platform_inbox_event");
        neo4jQuery("MATCH (n) DETACH DELETE n");
        blockingProjection.reset();
    }

    @Test
    void delayedKafkaReplayDoesNotBlockCommandsOrResurrectADeletedFollow() throws Exception {
        follows.follow(A, B);
        follows.unfollow(A, B);
        follows.follow(A, B);

        UUID replayId = UUID.fromString("00000000-0000-0000-0000-000000000010");
        blockingProjection.delayNextFollow();
        kafkaTemplate.send(TOPIC, A + ":" + B, legacyFollowEvent(replayId, "social-graph.follow.deleted.v1"))
                .get(10, TimeUnit.SECONDS);

        try {
            assertThat(blockingProjection.awaitEntered(10, TimeUnit.SECONDS)).isTrue();
            assertThat(follows.unfollow(A, B).changed()).isTrue();

            new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> projection.apply(
                            UUID.fromString("00000000-0000-0000-0000-000000000011"),
                            "social-graph.follow.deleted.v1",
                            A,
                            B));

            assertThat(followCount()).isZero();
            assertThat(fenceRevision()).isEqualTo(4L);
        } finally {
            blockingProjection.release();
        }

        assertThat(blockingProjection.awaitFinished(10, TimeUnit.SECONDS)).isTrue();
        assertThat(followCount()).isZero();
        assertThat(fenceRevision()).isEqualTo(4L);
    }

    private static String legacyFollowEvent(UUID eventId, String eventType) {
        return """
                {"eventId":"%s","eventType":"%s","eventVersion":1,"payload":{"followerUserId":"%s","followedUserId":"%s"}}
                """
                .formatted(eventId, eventType, A, B);
    }

    private static String neo4jQuery(String statement) throws Exception {
        return neo4jQuery(statement, Map.of());
    }

    private static String neo4jQuery(String statement, Map<String, String> parameters) throws Exception {
        String body = JSON.writeValueAsString(Map.of("statement", statement, "parameters", parameters));
        String credentials = Base64.getEncoder()
                .encodeToString(("neo4j:" + PASSWORD).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(queryUri())
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode())
                .as("Neo4j Query API response body: %s", response.body())
                .isEqualTo(202);
        JsonNode errors = JSON.readTree(response.body()).path("errors");
        assertThat(errors.isMissingNode() || errors.size() == 0)
                .as("Neo4j query errors: %s", errors)
                .isTrue();
        return response.body();
    }

    private static void awaitNeo4jConstraints() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        int readyConstraints = -1;
        while (System.nanoTime() < deadline) {
            String result = neo4jQuery("SHOW CONSTRAINTS YIELD name "
                    + "WHERE name IN ['social_graph_user_id', 'social_graph_projection_fence_key'] "
                    + "RETURN count(name) AS ready");
            readyConstraints = firstResultValues(result).path(0).path(0).asInt(-1);
            if (readyConstraints == 2) {
                return;
            }
            Thread.sleep(100);
        }
        assertThat(readyConstraints)
                .as("both Neo4j projection constraints become visible before timeout")
                .isEqualTo(2);
    }

    private static JsonNode firstResultValues(String responseBody) throws Exception {
        JsonNode data = JSON.readTree(responseBody).path("data");
        if (data.isArray()) {
            data = data.path(0);
        }
        return data.path("values");
    }

    private static URI queryUri() {
        return URI.create("http://" + neo4j.getHost() + ":" + neo4j.getMappedPort(7474) + "/db/neo4j/query/v2");
    }

    private int followCount() throws Exception {
        String body = query("MATCH (a:User {userId: $first})-[r:FOLLOWS]->(b:User {userId: $second}) "
                        + "RETURN count(r) AS count",
                Map.of("first", A.toString(), "second", B.toString()));
        return firstResultValues(body).path(0).path(0).asInt(-1);
    }

    private long fenceRevision() throws Exception {
        String key = "FOLLOW:" + A + ":" + B;
        String body = query(
                "MATCH (f:SocialGraphProjectionFence {edgeKey: $edgeKey}) RETURN f.revision AS revision",
                Map.of("edgeKey", key));
        return firstResultValues(body).path(0).path(0).asLong(-1);
    }

    private String query(String statement) throws Exception {
        return query(statement, Map.of());
    }

    private String query(String statement, Map<String, String> parameters) throws Exception {
        return neo4jQuery(statement, parameters);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProjectionTestConfiguration {
        @Bean
        @Primary
        BlockingProjection blockingProjection(Neo4jSocialGraphProjectionAdapter delegate) {
            return new BlockingProjection(delegate);
        }

        @Bean
        @Primary
        SocialGraphEventPublisher noOpSocialGraphEventPublisher() {
            return new SocialGraphEventPublisher() {
                @Override
                public void followCreated(UUID followerUserId, UUID followedUserId, Instant occurredAt) {}

                @Override
                public void followRemoved(UUID followerUserId, UUID followedUserId, Instant occurredAt) {}

                @Override
                public void connectionCreated(UUID userAId, UUID userBId, Instant occurredAt) {}

                @Override
                public void connectionRemoved(UUID userAId, UUID userBId, Instant occurredAt) {}
            };
        }
    }

    static class BlockingProjection implements SocialGraphProjectionRepository {
        private final Neo4jSocialGraphProjectionAdapter delegate;
        private final AtomicBoolean delay = new AtomicBoolean();
        private volatile CountDownLatch entered = new CountDownLatch(0);
        private volatile CountDownLatch release = new CountDownLatch(0);
        private volatile CountDownLatch finished = new CountDownLatch(0);

        BlockingProjection(Neo4jSocialGraphProjectionAdapter delegate) {
            this.delegate = delegate;
        }

        void reset() {
            delay.set(false);
            entered = new CountDownLatch(0);
            release = new CountDownLatch(0);
            finished = new CountDownLatch(0);
        }

        void delayNextFollow() {
            entered = new CountDownLatch(1);
            release = new CountDownLatch(1);
            finished = new CountDownLatch(1);
            delay.set(true);
        }

        boolean awaitEntered(long timeout, TimeUnit unit) throws InterruptedException {
            return entered.await(timeout, unit);
        }

        boolean awaitFinished(long timeout, TimeUnit unit) throws InterruptedException {
            return finished.await(timeout, unit);
        }

        void release() {
            release.countDown();
        }

        @Override
        public void applyFollow(UUID followerUserId, UUID followedUserId, boolean exists, long revision) {
            boolean delayed = delay.compareAndSet(true, false);
            try {
                if (delayed) {
                    entered.countDown();
                    if (!release.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to release delayed Neo4j write");
                    }
                }
                delegate.applyFollow(followerUserId, followedUserId, exists, revision);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while delaying Neo4j write", ex);
            } finally {
                if (delayed) {
                    finished.countDown();
                }
            }
        }

        @Override
        public void applyConnection(UUID userAId, UUID userBId, boolean exists, long revision) {
            delegate.applyConnection(userAId, userBId, exists, revision);
        }
    }
}
