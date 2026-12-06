package com.tutornet.socialgraph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        properties = {
            "platform.messaging.outbox.enabled=true",
            "platform.messaging.inbox.enabled=true",
            "platform.messaging.kafka.enabled=true",
            "platform.observability.client-logging.enabled=true"
        })
@ActiveProfiles("test")
@Testcontainers
class SocialGraphPersistenceIT {
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B = UUID.fromString("80000000-0000-0000-0000-000000000002");

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:4.1.0"));

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    FollowServicePort follows;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute(
                "TRUNCATE follows, connections, social_graph_edge_revision, platform_outbox_event, platform_inbox_event");
    }

    @Test
    void databaseEnforcesCanonicalPairsAndSuppliesTheDesignedLookupIndexes() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO follows VALUES (?, ?, now())", A, A))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO connections VALUES (?, ?, now())", B, A))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForList("""
                        SELECT indexname FROM pg_indexes
                        WHERE schemaname = current_schema() AND tablename IN ('follows', 'connections')
                        """, String.class))
                .contains(
                        "idx_follows_followed_user_id",
                        "idx_follows_follower_created_at",
                        "idx_follows_followed_created_at",
                        "idx_connections_user_b_id");
    }

    @Test
    void oppositeConcurrentFollowsCreateExactlyOneCanonicalConnection() throws Exception {
        concurrent(() -> follows.follow(A, B), () -> follows.follow(B, A));
        assertThat(count("follows")).isEqualTo(2);
        assertThat(count("connections")).isEqualTo(1);
        assertThat(follows.isConnected(B, A)).isTrue();
        assertThat(events("social-graph.follow.created.v1")).isEqualTo(2);
        assertThat(events("social-graph.connection.created.v1")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT user_a_id FROM connections", UUID.class))
                .isEqualTo(A);
    }

    @Test
    void concurrentUnfollowsRemoveTheConnectionOnlyOnce() throws Exception {
        follows.follow(A, B);
        follows.follow(B, A);
        jdbc.execute("TRUNCATE platform_outbox_event");
        concurrent(() -> follows.unfollow(A, B), () -> follows.unfollow(B, A));
        assertThat(count("follows")).isZero();
        assertThat(count("connections")).isZero();
        assertThat(events("social-graph.follow.deleted.v1")).isEqualTo(2);
        assertThat(events("social-graph.connection.deleted.v1")).isEqualTo(1);
    }

    @Test
    void reverseFollowRacingWithUnfollowDoesNotLeaveAStaleConnection() throws Exception {
        for (int i = 0; i < 12; i++) {
            reset();
            follows.follow(A, B);
            concurrent(() -> follows.follow(B, A), () -> follows.unfollow(A, B));
            assertThat(count("follows")).isEqualTo(1);
            assertThat(follows.isConnected(A, B)).isFalse();
        }
    }

    @Test
    void repeatedCommandsDoNotCreateAdditionalOutboxEvents() {
        follows.follow(A, B);
        Object createdAt = jdbc.queryForObject("SELECT created_at FROM follows", Object.class);
        assertThat(follows.follow(A, B).changed()).isFalse();
        assertThat(jdbc.queryForObject("SELECT created_at FROM follows", Object.class))
                .isEqualTo(createdAt);
        follows.follow(B, A);
        assertThat(follows.follow(B, A).changed()).isFalse();
        follows.unfollow(A, B);
        assertThat(follows.unfollow(A, B).changed()).isFalse();
        assertThat(count("platform_outbox_event")).isEqualTo(5);
        assertThat(count("connections")).isZero();
    }

    @Test
    void projectionRevisionsAdvanceOnlyOnRelationshipTransitionsAndSurviveDeletion() {
        follows.follow(A, B);
        assertRevision("FOLLOW", A, B, 1, true);

        follows.follow(A, B);
        assertRevision("FOLLOW", A, B, 1, true);

        follows.unfollow(A, B);
        assertRevision("FOLLOW", A, B, 2, false);

        follows.unfollow(A, B);
        assertRevision("FOLLOW", A, B, 2, false);

        follows.follow(A, B);
        assertRevision("FOLLOW", A, B, 3, true);

        follows.follow(B, A);
        assertRevision("CONNECTION", A, B, 1, true);

        follows.follow(B, A);
        assertRevision("CONNECTION", A, B, 1, true);

        follows.unfollow(B, A);
        assertRevision("CONNECTION", A, B, 2, false);
    }

    @Test
    void outboxInsertFailureRollsBackBothTheReverseFollowAndConnection() {
        follows.follow(A, B);
        jdbc.execute("TRUNCATE platform_outbox_event");
        jdbc.execute("""
                CREATE FUNCTION reject_test_outbox() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'test outbox rejection'; END $$
                """);
        jdbc.execute("""
                CREATE TRIGGER reject_test_outbox BEFORE INSERT ON platform_outbox_event
                FOR EACH ROW EXECUTE FUNCTION reject_test_outbox()
                """);
        try {
            assertThatThrownBy(() -> follows.follow(B, A)).isInstanceOf(RuntimeException.class);
            assertThat(count("follows")).isEqualTo(1);
            assertThat(count("connections")).isZero();
            assertThat(count("platform_outbox_event")).isZero();
        } finally {
            jdbc.execute("DROP TRIGGER reject_test_outbox ON platform_outbox_event");
            jdbc.execute("DROP FUNCTION reject_test_outbox()");
        }
    }

    private void concurrent(Callable<?> first, Callable<?> second) throws Exception {
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var one = executor.submit(() -> {
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                return first.call();
            });
            var two = executor.submit(() -> {
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                return second.call();
            });
            start.countDown();
            one.get(20, TimeUnit.SECONDS);
            two.get(20, TimeUnit.SECONDS);
        }
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private int events(String type) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM platform_outbox_event WHERE event_type = ?", Integer.class, type);
    }

    private void assertRevision(String edgeType, UUID userAId, UUID userBId, long revision, boolean exists) {
        assertThat(jdbc.queryForObject(
                        "SELECT revision FROM social_graph_edge_revision "
                                + "WHERE edge_type = ? AND user_a_id = ? AND user_b_id = ?",
                        Long.class,
                        edgeType,
                        userAId,
                        userBId))
                .isEqualTo(revision);
        assertThat(jdbc.queryForObject(
                        "SELECT edge_exists FROM social_graph_edge_revision "
                                + "WHERE edge_type = ? AND user_a_id = ? AND user_b_id = ?",
                        Boolean.class,
                        edgeType,
                        userAId,
                        userBId))
                .isEqualTo(exists);
    }
}
