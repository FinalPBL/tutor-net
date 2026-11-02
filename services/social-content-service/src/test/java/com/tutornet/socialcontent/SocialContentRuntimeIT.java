package com.tutornet.socialcontent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialcontent.application.usecase.SocialContentUseCase;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxPublisherJob;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "logging.file.name=target/test-logs/runtime.log",
            "platform.security.mode=DENY_ALL",
            "platform.messaging.outbox.poll-interval=600000"
        })
@Testcontainers(disabledWithoutDocker = true)
class SocialContentRuntimeIT {
    private static final String TOPIC = "social-content.runtime-test.v1";

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.0");

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
        properties.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        properties.add("social-content.events-topic", () -> TOPIC);
    }

    @Autowired
    SocialContentUseCase content;

    @Autowired
    OutboxPublisherJob publisher;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @Autowired
    Environment environment;

    @Test
    void startsFullApplicationAndKeepsDefaultSecurity() throws Exception {
        String base = "http://localhost:" + environment.getProperty("local.server.port");
        try (HttpClient http = HttpClient.newHttpClient()) {
            var health = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/actuator/health"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(health.statusCode()).isEqualTo(200);
            var posts = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/api/v1/posts")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(posts.statusCode()).isIn(401, 403);
        }
    }

    @Test
    void commitsPostAndPublishesItsOutboxEventToRealKafka() throws Exception {
        UUID author = UUID.randomUUID();
        var post = content.createPost(author, "Runtime verification", null);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM posts WHERE id=?", Long.class, post.id()))
                .isEqualTo(1L);
        var comment = content.createComment(author, post.id(), "An actual comment");
        assertThat(content.listComments(post.id(), 20, 0)).extracting("id").contains(comment.id());
        assertThat(content.toggleLike(author, post.id())).isTrue();
        assertThat(content.toggleLike(author, post.id())).isFalse();
        try (var consumer = new KafkaConsumer<String, String>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "social-content-runtime-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class))) {
            consumer.subscribe(List.of(TOPIC));
            publisher.publishBatch();
            Instant deadline = Instant.now().plusSeconds(45);
            while (Instant.now().isBefore(deadline)) {
                for (var record : consumer.poll(Duration.ofSeconds(1))) {
                    if (post.id().toString().equals(record.key())) {
                        var event = json.readTree(record.value());
                        assertThat(event.path("eventType").asText()).isEqualTo("PostCreated");
                        assertThat(event.path("producer").asText()).isEqualTo("social-content-service");
                        assertThat(event.path("payload").path("authorUserId").asText())
                                .isEqualTo(author.toString());
                        assertThat(event.path("payload").path("createdAt").isTextual())
                                .isTrue();
                        return;
                    }
                }
            }
            throw new AssertionError("No PostCreated event was delivered to Kafka.");
        }
    }

    @Test
    void rollsBackPostWhenOutboxInsertFails() {
        UUID author = UUID.randomUUID();
        jdbc.execute(
                "CREATE FUNCTION reject_test_outbox() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'outbox unavailable'; END $$");
        jdbc.execute(
                "CREATE TRIGGER reject_test_outbox BEFORE INSERT ON platform_outbox_event FOR EACH ROW EXECUTE FUNCTION reject_test_outbox()");
        try {
            assertThatThrownBy(() -> content.createPost(author, "Must roll back", null))
                    .isInstanceOf(RuntimeException.class)
                    .hasStackTraceContaining("outbox unavailable");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM posts WHERE author_user_id=?", Long.class, author))
                    .isZero();
        } finally {
            jdbc.execute("DROP TRIGGER reject_test_outbox ON platform_outbox_event");
            jdbc.execute("DROP FUNCTION reject_test_outbox()");
        }
    }
}
