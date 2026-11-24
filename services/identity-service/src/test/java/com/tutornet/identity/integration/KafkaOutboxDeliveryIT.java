package com.tutornet.identity.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.application.port.out.IdentityMailTransport;
import com.tutornet.identity.platform.persistence.outbox.OutboxPublisherJob;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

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
            "platform.messaging.outbox.enabled=true",
            "platform.messaging.kafka.enabled=true",
            "spring.kafka.properties.security.protocol=PLAINTEXT",
            "identity.provisioning.enabled=true",
            "identity.provisioning.topic=identity.user-events.v1",
            "spring.kafka.producer.properties[max.block.ms]=3000",
            "spring.kafka.producer.properties[delivery.timeout.ms]=5000",
            "spring.kafka.producer.properties[request.timeout.ms]=1000",
            "spring.kafka.producer.properties[retries]=0",
            "spring.jpa.hibernate.ddl-auto=validate"
        })
@ActiveProfiles("test")
class KafkaOutboxDeliveryIT {
    private static final String TOPIC = "identity.user-events.v1";
    private static final String PASSWORD = "A strong passphrase 2026!";
    private static final Path KEY_DIR = keys();

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.0");

    @MockitoBean(name = "identityMailTransport")
    IdentityMailTransport identityMailTransport;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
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
    JdbcTemplate jdbc;

    @Autowired
    DefaultKafkaProducerFactory<String, String> kafkaProducerFactory;

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @BeforeEach
    void ensureKafkaTopicExists() throws Exception {
        ensureTopicExists();
    }

    @Test
    void springBootAutoConfiguresTheRealKafkaTemplate() {
        assertThat(kafkaTemplate).isNotNull();
        assertThat(kafkaProducerFactory).isNotNull();
    }

    @Autowired
    OutboxPublisherJob publisher;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void publishesNewLocalRegistrationWithTheProfileCreatedContract() throws Exception {
        UUID userId = registeredUser();
        var before = outbox(userId);

        assertThat(before.get("status")).isEqualTo("PENDING");

        publisher.publishBatch();
        ConsumerRecord<String, String> record = consume(userId);
        JsonNode envelope = json.readTree(record.value());

        assertThat(record.topic()).isEqualTo(TOPIC);
        assertThat(record.key()).isEqualTo(userId.toString());
        assertThat(envelope.path("eventId").asText()).isEqualTo(before.get("id").toString());
        assertThat(UUID.fromString(envelope.path("eventId").asText())).isNotNull();
        assertThat(envelope.path("eventType").asText()).isEqualTo("identity.user.created");
        assertThat(envelope.path("eventVersion").asInt()).isEqualTo(1);
        assertThat(envelope.path("producer").asText()).isEqualTo("identity-service");
        assertThat(envelope.path("occurredAt").isMissingNode()).isFalse();
        assertThat(envelope.path("occurredAt").isNull()).isFalse();
        assertThat(envelope.path("payload").path("userId").asText()).isEqualTo(userId.toString());
        assertThat(envelope.path("payload").fieldNames()).toIterable().containsExactly("userId");
        assertThat(record.value()).doesNotContain("password", "credential", "email", "fullName");
        assertThat(outbox(userId).get("status")).isEqualTo("PUBLISHED");
        assertThat(outbox(userId).get("payload")).isEqualTo(before.get("payload"));
    }

    @Test
    void failedBrokerDeliveryRemainsRetryableWithStableEnvelopeIdentity() throws Exception {
        UUID userId = registeredUser();
        var before = outbox(userId);

        kafka.stop();
        publisher.publishBatch();
        var failed = outbox(userId);
        assertThat(failed.get("status")).isEqualTo("FAILED");
        assertThat(failed.get("id")).isEqualTo(before.get("id"));
        assertThat(failed.get("payload")).isEqualTo(before.get("payload"));

        kafka.start();
        kafkaProducerFactory.updateConfigs(
                Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()));
        kafkaProducerFactory.reset();
        ensureTopicExists();
        await().atMost(Duration.ofSeconds(20))
                .pollInterval(Duration.ofSeconds(1))
                .untilAsserted(() -> {
                    publisher.publishBatch();
                    assertThat(outbox(userId).get("status")).isEqualTo("PUBLISHED");
                });

        ConsumerRecord<String, String> record = consume(userId);
        assertThat(json.readTree(record.value()).path("eventId").asText())
                .isEqualTo(before.get("id").toString());
        assertThat(outbox(userId).get("payload")).isEqualTo(before.get("payload"));
    }

    @Autowired
    com.tutornet.identity.application.port.out.IdentityMailQueue mailQueue;

    private UUID registeredUser() {
        String email = email();
        auth.register(email);
        var delivery = mailQueue.claim(java.time.Instant.now()).orElseThrow();
        assertThat(delivery.email()).isEqualTo(email);
        assertThat(delivery.purpose()).isEqualTo("COMPLETE_REGISTRATION");
        mailQueue.complete(delivery);
        return auth.completeRegistration(delivery.token(), PASSWORD).userId();
    }

    @AfterEach
    void restoreKafkaForTheNextTest() throws Exception {
        if (!kafka.isRunning()) {
            kafka.start();
            kafkaProducerFactory.updateConfigs(
                    Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()));
            kafkaProducerFactory.reset();
            ensureTopicExists();
        }
    }

    private void ensureTopicExists() throws Exception {
        Properties properties = new Properties();
        properties.put("bootstrap.servers", kafka.getBootstrapServers());
        try (AdminClient admin = AdminClient.create(properties)) {
            try {
                admin.createTopics(List.of(new NewTopic(TOPIC, 1, (short) 1)))
                        .all()
                        .get(15, TimeUnit.SECONDS);
            } catch (ExecutionException ex) {
                if (!(ex.getCause() instanceof TopicExistsException)) {
                    throw ex;
                }
            }
        }
    }

    private ConsumerRecord<String, String> consume(UUID userId) {
        Properties properties = new Properties();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, "identity-outbox-it-" + UUID.randomUUID());
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        try (KafkaConsumer<String, String> consumer =
                new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(250))) {
                    if (userId.toString().equals(record.key())) return record;
                }
            }
        }
        throw new AssertionError("Timed out waiting for Kafka event for " + userId);
    }

    private java.util.Map<String, Object> outbox(UUID userId) {
        return jdbc.queryForMap(
                "SELECT id,status,payload FROM platform_outbox_event WHERE message_key=?", userId.toString());
    }

    private static String email() {
        return "kafka-it-" + UUID.randomUUID() + "@example.test";
    }

    private static Path keys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var pair = generator.generateKeyPair();
            Path directory = Files.createTempDirectory("identity-kafka-it-keys");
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
