package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.review.ReviewApplication;
import com.tutornet.review.application.port.in.ReviewOperations;
import com.tutornet.review.application.port.out.ReviewActor;
import com.tutornet.review.application.port.out.ReviewEligibility;
import com.tutornet.review.domain.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

@SpringBootTest(
        classes = {ReviewApplication.class, ReviewServiceIT.Dependencies.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"platform.security.mode=DENY_ALL", "platform.messaging.kafka.enabled=false"})
@Testcontainers(disabledWithoutDocker = true)
class ReviewServiceIT {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withLabel("ao.session", System.getenv().getOrDefault("AO_SESSION_ID", "local-review-tests"));

    static final UUID LEARNER = UUID.randomUUID(), TUTOR = UUID.randomUUID();

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
    }

    @TestConfiguration
    static class Dependencies {
        @Bean
        @Primary
        ReviewActor testActor() {
            return () -> new ReviewActor.Actor(LEARNER, true);
        }

        @Bean
        @Primary
        ReviewEligibility testEligibility() {
            return relation -> new ReviewEligibility.Evidence(relation, LEARNER, TUTOR, 1);
        }
    }

    @Autowired
    ReviewOperations service;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactions;

    @BeforeEach
    void reset() {
        jdbc.execute("TRUNCATE reviews,tutor_reputation_summaries,platform_outbox_event");
    }

    int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private void assertOutbox(int reviewsCreated, int visibilityChanges) {
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < reviewsCreated; i++) {
            expected.add("review.events.v1:review.created");
            expected.add("review.events.v1:reputation.updated");
            expected.add("search.reputation.v1:search.reputation.snapshot");
        }
        expected.addAll(Collections.nCopies(visibilityChanges, "review.events.v1:review.visibility-changed"));

        assertThat(jdbc.queryForList("SELECT topic || ':' || event_type FROM platform_outbox_event", String.class))
                .containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void reviewSummaryAndEventsCommitTogetherAndDuplicateDoesNotChangeThem() {
        UUID relationship = UUID.randomUUID();
        var r = service.create(relationship, 5, "good");
        assertThat(count("reviews")).isEqualTo(1);
        assertOutbox(1, 0);
        assertThat(service.reputation(TUTOR).averageRating()).isEqualByComparingTo("5.00");
        assertThatThrownBy(() -> service.create(relationship, 1, "duplicate")).isInstanceOf(ReviewFailure.class);
        assertThat(count("reviews")).isEqualTo(1);
        assertOutbox(1, 0);
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(1);
    }

    @Test
    void hiddenRatingsStillCountAndRestorationDoesNotDoubleCount() {
        var r = service.create(UUID.randomUUID(), 4, "hidden content");
        service.moderate(r.id(), Review.Status.HIDDEN);
        assertThat(service.get(r.id()).comment()).isNull();
        assertThat(service.list(TUTOR, 0, 20).getFirst().comment()).isNull();
        assertThat(service.reputation(TUTOR).averageRating()).isEqualByComparingTo("4.00");
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(1);
        service.moderate(r.id(), Review.Status.HIDDEN);
        assertOutbox(1, 1);
        service.moderate(r.id(), Review.Status.VISIBLE);
        assertOutbox(1, 2);
        assertThat(service.get(r.id()).comment()).isEqualTo("hidden content");
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(1);
    }

    @Test
    void roundsHalfUpFromOriginalRatings() {
        for (int i = 0; i < 7; i++) service.create(UUID.randomUUID(), 4, null);
        service.create(UUID.randomUUID(), 5, null);
        assertThat(service.reputation(TUTOR).averageRating()).isEqualByComparingTo("4.13");
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(8);
    }

    @Test
    void rollbackRemovesReviewSummaryAndOutbox() {
        var transaction = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> transaction.execute(status -> {
                    service.create(UUID.randomUUID(), 5, null);
                    throw new IllegalStateException("Force rollback after outbox enqueue");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count("reviews")).isZero();
        assertThat(count("tutor_reputation_summaries")).isZero();
        assertThat(count("platform_outbox_event")).isZero();
    }

    @Test
    void concurrentDifferentRelationshipsDoNotLoseRatings() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var a = pool.submit(() -> {
                start.await();
                return service.create(UUID.randomUUID(), 1, null);
            });
            var b = pool.submit(() -> {
                start.await();
                return service.create(UUID.randomUUID(), 5, null);
            });
            start.countDown();
            a.get(20, TimeUnit.SECONDS);
            b.get(20, TimeUnit.SECONDS);
        }
        assertThat(service.reputation(TUTOR).averageRating()).isEqualByComparingTo("3.00");
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(2);
        assertOutbox(2, 0);
    }

    @Test
    void concurrentSameRelationshipHasOnlyOneWinner() throws Exception {
        UUID relationship = UUID.randomUUID();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Callable<Boolean> create = () -> {
                start.await();
                try {
                    service.create(relationship, 5, null);
                    return true;
                } catch (ReviewFailure e) {
                    return false;
                }
            };
            var a = pool.submit(create);
            var b = pool.submit(create);
            start.countDown();
            assertThat(List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(count("reviews")).isEqualTo(1);
        assertThat(service.reputation(TUTOR).reviewCount()).isEqualTo(1);
        assertOutbox(1, 0);
    }

    @Test
    void databaseRejectsInvalidRatingsAndSelfReview() {
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO reviews VALUES (?,?,?,?,6,null,'VISIBLE',now(),now())",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        LEARNER,
                        TUTOR))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO reviews VALUES (?,?,?,?,5,null,'VISIBLE',now(),now())",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        LEARNER,
                        LEARNER))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void outboxFailureRollsBackBusinessWrites() {
        jdbc.execute(
                "ALTER TABLE platform_outbox_event ADD CONSTRAINT reject_test_event CHECK (event_type <> 'review.created')");
        try {
            assertThatThrownBy(() -> service.create(UUID.randomUUID(), 5, null)).isInstanceOf(RuntimeException.class);
            assertThat(count("reviews")).isZero();
            assertThat(count("tutor_reputation_summaries")).isZero();
            assertThat(count("platform_outbox_event")).isZero();
        } finally {
            jdbc.execute("ALTER TABLE platform_outbox_event DROP CONSTRAINT reject_test_event");
        }
    }

    @Test
    void listPageUsesStableIdOrderAndCompleteTutorScopedPages() {
        var at = java.sql.Timestamp.from(java.time.Instant.parse("2026-01-01T00:00:00Z"));
        var otherTutor = new UUID(TUTOR.getMostSignificantBits(), TUTOR.getLeastSignificantBits() ^ 1);
        if (otherTutor.equals(LEARNER))
            otherTutor = new UUID(TUTOR.getMostSignificantBits(), TUTOR.getLeastSignificantBits() ^ 2);
        var ids = List.of(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3), new UUID(0, 4), new UUID(0, 5));
        String insert = "INSERT INTO reviews "
                + "(id, learning_relationship_id, learner_user_id, tutor_user_id, rating, comment, status, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, 5, NULL, 'VISIBLE', ?, ?)";

        for (int index : List.of(1, 4, 0, 3, 2)) {
            jdbc.update(insert, ids.get(index), new UUID(0, 101 + index), LEARNER, TUTOR, at, at);
        }
        jdbc.update(insert, new UUID(0, 9), new UUID(0, 109), LEARNER, otherTutor, at, at);

        var first = service.listPage(TUTOR, 0, 2);
        var second = service.listPage(TUTOR, 1, 2);
        var last = service.listPage(TUTOR, 2, 2);
        var empty = service.listPage(TUTOR, 3, 2);

        assertThat(first.items()).extracting(Review::id).containsExactly(ids.get(4), ids.get(3));
        assertThat(second.items()).extracting(Review::id).containsExactly(ids.get(2), ids.get(1));
        assertThat(last.items()).extracting(Review::id).containsExactly(ids.get(0));
        assertThat(empty.items()).isEmpty();
        assertThat(first.hasNext()).isTrue();
        assertThat(second.hasNext()).isTrue();
        assertThat(last.hasNext()).isFalse();
        assertThat(empty.hasNext()).isFalse();

        var allIds = java.util.stream.Stream.of(first, second, last)
                .flatMap(page -> page.items().stream())
                .map(Review::id)
                .toList();
        assertThat(allIds)
                .containsExactly(ids.get(4), ids.get(3), ids.get(2), ids.get(1), ids.get(0))
                .doesNotHaveDuplicates();
        assertThat(allIds).doesNotContain(new UUID(0, 9));
    }

    @org.springframework.beans.factory.annotation.Value("${local.server.port}")
    int port;

    @Test
    void defaultSecurityDeniesBusinessEndpoints() throws Exception {
        var response = java.net.http.HttpClient.newHttpClient()
                .send(
                        java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                                        "http://127.0.0.1:" + port + "/api/v1/tutors/" + TUTOR + "/reputation"))
                                .GET()
                                .build(),
                        java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
    }
}
