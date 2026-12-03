package com.tutornet.identity.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.application.port.in.IdentityMailDelivery;
import com.tutornet.identity.application.port.out.IdentityMailTransport;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** Become a Tutor end to end: Profile's decision on Kafka grants or revokes TUTOR in Identity's database. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "identity.auth.enabled=true",
            "identity.auth.issuer=http://localhost:8080",
            "identity.auth.audience=tutornet-api",
            "identity.auth.key-id=test-key",
            "identity.auth.mail-from=identity@example.test",
            "identity.auth.verification-url=http://localhost:3000/verify-email",
            "identity.auth.reset-url=http://localhost:3000/reset-password",
            "identity.auth.mail-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            "platform.scheduling.enabled=false",
            "platform.messaging.kafka.enabled=true",
            "platform.messaging.inbox.enabled=true",
            "identity.tutor-verification.enabled=true",
            "spring.kafka.properties.security.protocol=PLAINTEXT",
            "spring.jpa.hibernate.ddl-auto=validate"
        })
@ActiveProfiles("test")
class TutorVerificationKafkaIT {
    private static final String TOPIC = "profile.events.v1";
    private static final String PASSWORD = "A strong passphrase 2026!";
    private static final Path KEY_DIR = keys();

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.0");

    @MockitoBean(name = "identityMailTransport")
    IdentityMailTransport identityMailTransport;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        // Topics exist before the listener subscribes; the DLT mirrors the single source partition.
        Properties admin = new Properties();
        admin.put("bootstrap.servers", kafka.getBootstrapServers());
        try (AdminClient client = AdminClient.create(admin)) {
            client.createTopics(List.of(new NewTopic(TOPIC, 1, (short) 1), new NewTopic(TOPIC + ".DLT", 1, (short) 1)))
                    .all()
                    .get();
        }
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("identity.auth.private-key", () -> KEY_DIR.resolve("private.pem")
                .toString());
        registry.add(
                "identity.auth.public-key", () -> KEY_DIR.resolve("public.pem").toString());
    }

    @Autowired
    AuthOperations auth;

    @Autowired
    IdentityMailDelivery mailDelivery;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void verifiedDecisionGrantsTutorOnceAndRejectionRevokesIt() throws Exception {
        UUID learner = completedUser(email());
        UUID admin = completedUser(email());
        UUID verified = UUID.randomUUID();

        send(learner, event(verified, learner, "VERIFIED", admin));
        await().atMost(Duration.ofSeconds(30)).until(() -> roles(learner).contains("TUTOR"));

        // Redelivery of the same event (same eventId) must not write a second grant.
        send(learner, event(verified, learner, "VERIFIED", admin));
        send(learner, event(UUID.randomUUID(), learner, "REJECTED", admin));
        await().atMost(Duration.ofSeconds(30)).until(() -> !roles(learner).contains("TUTOR"));

        assertThat(roles(learner)).contains("LEARNER");
        assertThat(audits(learner, "ROLE_GRANTED:TUTOR")).isEqualTo(1);
        assertThat(audits(learner, "ROLE_REVOKED:TUTOR")).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT actor_user_id FROM identity_security_audit WHERE target_user_id=? AND action=?",
                        UUID.class,
                        learner,
                        "ROLE_GRANTED:TUTOR"))
                .isEqualTo(admin);
    }

    @Test
    void malformedDecisionGoesToTheDeadLetterTopicWithoutChangingRoles() throws Exception {
        UUID learner = completedUser(email());
        send(learner, event(UUID.randomUUID(), learner, "MAYBE", UUID.randomUUID()));

        Properties properties = new Properties();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-it-" + UUID.randomUUID());
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        try (var consumer = new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC + ".DLT"));
            await().atMost(Duration.ofSeconds(60)).until(() -> {
                for (var record : consumer.poll(Duration.ofMillis(500)))
                    if (learner.toString().equals(record.key())) return true;
                return false;
            });
        }
        assertThat(roles(learner)).containsExactly("LEARNER");
    }

    private void send(UUID key, String value) throws Exception {
        kafkaTemplate.send(TOPIC, key.toString(), value).get();
    }

    private static String event(UUID eventId, UUID user, String status, UUID admin) {
        return """
            {"eventId":"%s","eventType":"profile.tutor.verification.decided","eventVersion":1,
             "occurredAt":"2026-12-03T00:00:00Z","producer":"profile-service",
             "payload":{"userId":"%s","status":"%s","decidedBy":"%s","decidedAt":"2026-12-03T00:00:00Z"}}
            """.formatted(eventId, user, status, admin);
    }

    /** Email-first registration: the mailbox owner completes it with the token from the registration mail. */
    private UUID completedUser(String email) {
        auth.register(email);
        mailDelivery.deliverBatch();
        var token = ArgumentCaptor.forClass(String.class);
        verify(identityMailTransport).send(eq(email), eq("COMPLETE_REGISTRATION"), token.capture());
        return auth.completeRegistration(token.getValue(), PASSWORD).userId();
    }

    private List<String> roles(UUID user) {
        return jdbc.queryForList(
                "SELECT r.code FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=?",
                String.class,
                user);
    }

    private long audits(UUID user, String action) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM identity_security_audit WHERE target_user_id=? AND action=?",
                Long.class,
                user,
                action);
    }

    private static String email() {
        return "tutor-it-" + UUID.randomUUID() + "@example.test";
    }

    private static Path keys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var pair = generator.generateKeyPair();
            Path directory = Files.createTempDirectory("identity-tutor-it-keys");
            Files.writeString(
                    directory.resolve("private.pem"),
                    pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(
                    directory.resolve("public.pem"),
                    pem("PUBLIC KEY", pair.getPublic().getEncoded()));
            return directory;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String pem(String type, byte[] bytes) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(bytes)
                + "\n-----END " + type + "-----\n";
    }
}
