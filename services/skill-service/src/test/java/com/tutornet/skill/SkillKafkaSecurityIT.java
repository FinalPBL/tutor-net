package com.tutornet.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import com.tutornet.skill.application.port.in.SkillServicePort;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLHandshakeException;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.SaslAuthenticationException;
import org.apache.kafka.common.errors.TopicAuthorizationException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"platform.messaging.kafka.enabled=true", "platform.messaging.outbox.poll-interval=200"})
class SkillKafkaSecurityIT {
    private static final String TOPIC = "skill.events";
    private static final String OBSERVER_GROUP = "skill-security-observer-" + UUID.randomUUID();

    private static final KafkaSecurityTestSupport.TlsMaterial TLS = createTls();

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaSecurityTestSupport.SecureKafkaContainer kafka =
            new KafkaSecurityTestSupport.SecureKafkaContainer(TLS, TOPIC);

    @Autowired
    private SubjectServicePort subjects;

    @Autowired
    private SkillServicePort skills;

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", SkillKafkaSecurityIT::bootstrap);
        registry.add("spring.kafka.properties.security.protocol", () -> "SASL_SSL");
        registry.add("spring.kafka.properties.sasl.mechanism", () -> "SCRAM-SHA-256");
        registry.add(
                "spring.kafka.properties.sasl.jaas.config",
                () -> KafkaSecurityTestSupport.jaas(
                        KafkaSecurityTestSupport.PUBLISHER, KafkaSecurityTestSupport.PUBLISHER_PASSWORD));
        registry.add("spring.kafka.properties.ssl.truststore.location", () -> TLS.truststore.toString());
        registry.add("spring.kafka.properties.ssl.truststore.password", () -> KafkaSecurityTestSupport.STORE_PASSWORD);
        registry.add("spring.kafka.properties.ssl.truststore.type", () -> "PKCS12");
        registry.add("spring.kafka.properties.ssl.endpoint.identification.algorithm", () -> "HTTPS");
        registry.add("spring.kafka.producer.properties.security.protocol", () -> "SASL_SSL");
        registry.add("spring.kafka.producer.properties.sasl.mechanism", () -> "SCRAM-SHA-256");
        registry.add(
                "spring.kafka.producer.properties.sasl.jaas.config",
                () -> KafkaSecurityTestSupport.jaas(
                        KafkaSecurityTestSupport.PUBLISHER, KafkaSecurityTestSupport.PUBLISHER_PASSWORD));
        registry.add("spring.kafka.producer.properties.ssl.truststore.location", () -> TLS.truststore.toString());
        registry.add(
                "spring.kafka.producer.properties.ssl.truststore.password",
                () -> KafkaSecurityTestSupport.STORE_PASSWORD);
        registry.add("spring.kafka.producer.properties.ssl.truststore.type", () -> "PKCS12");
        registry.add("spring.kafka.producer.properties.ssl.endpoint.identification.algorithm", () -> "HTTPS");
    }

    @BeforeAll
    static void brokerIsSecured() {
        assertThat(kafka.getContainerInfo().getConfig().getImage()).isEqualTo(KafkaSecurityTestSupport.IMAGE);
    }

    @AfterAll
    static void removeEphemeralTlsMaterial() throws Exception {
        TLS.close();
    }

    @Test
    void validScramCredentialsEstablishTrustedTlsConnection() throws Exception {
        try (Admin admin = Admin.create(KafkaSecurityTestSupport.clientProperties(
                bootstrap(),
                KafkaSecurityTestSupport.ADMIN,
                KafkaSecurityTestSupport.ADMIN_PASSWORD,
                TLS.truststore))) {
            assertThat(admin.describeCluster().nodes().get(30, TimeUnit.SECONDS))
                    .isNotEmpty();
        }
    }

    @Test
    void invalidTrustCertificateIsRejected() {
        assertThatThrownBy(() -> describeCluster(
                        KafkaSecurityTestSupport.ADMIN,
                        KafkaSecurityTestSupport.ADMIN_PASSWORD,
                        TLS.wrongTruststore,
                        bootstrap()))
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SSLHandshakeException.class));
    }

    @Test
    void invalidHostnameIsRejectedWithEndpointIdentificationEnabled() {
        String wrongHostname = "127.0.0.1:" + kafka.getMappedPort(9092);
        assertThatThrownBy(() -> describeCluster(
                        KafkaSecurityTestSupport.ADMIN,
                        KafkaSecurityTestSupport.ADMIN_PASSWORD,
                        TLS.truststore,
                        wrongHostname))
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SSLHandshakeException.class));
    }

    @Test
    void invalidScramPasswordIsRejected() {
        assertThatThrownBy(() ->
                        describeCluster(KafkaSecurityTestSupport.ADMIN, "wrong-password", TLS.truststore, bootstrap()))
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SaslAuthenticationException.class));
    }

    @Test
    void anonymousClientCannotAuthenticateToClientListener() {
        assertThatThrownBy(() -> {
                    try (Admin admin = Admin.create(
                            KafkaSecurityTestSupport.anonymousClientProperties(bootstrap(), TLS.truststore))) {
                        admin.describeCluster().nodes().get(30, TimeUnit.SECONDS);
                    }
                })
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SaslAuthenticationException.class));
    }

    @Test
    void anonymousClientCannotPublishToProtectedTopic() {
        Map<String, Object> properties =
                KafkaSecurityTestSupport.anonymousClientProperties(bootstrap(), TLS.truststore);
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        assertThatThrownBy(() -> {
                    try (KafkaProducer<String, String> producer = new KafkaProducer<>(properties)) {
                        producer.send(new ProducerRecord<>(TOPIC, "anonymous", "denied"))
                                .get(30, TimeUnit.SECONDS);
                    }
                })
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SaslAuthenticationException.class));
    }

    @Test
    void controllerListenerIsInternalOnly() {
        assertThatThrownBy(() -> kafka.getMappedPort(9094)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unauthorizedWriterReceivesTopicAuthorizationException() {
        Map<String, Object> properties = KafkaSecurityTestSupport.clientProperties(
                bootstrap(),
                KafkaSecurityTestSupport.UNAUTHORIZED,
                KafkaSecurityTestSupport.UNAUTHORIZED_PASSWORD,
                TLS.truststore);
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(properties)) {
            assertThatThrownBy(() -> producer.send(new ProducerRecord<>(TOPIC, "unauthorized", "denied"))
                            .get(30, TimeUnit.SECONDS))
                    .satisfies(failure ->
                            KafkaSecurityTestSupport.assertCause(failure, TopicAuthorizationException.class));
        }
    }

    @Test
    void realSkillOutboxPublishesThroughAuthenticatedPublisher() {
        var subject = subjects.createSubject("SEC-" + UUID.randomUUID(), "Security", "Security");
        UUID skillId = skills.createSkill("Secure Kafka", "Secure Kafka", Set.of(subject.getId()))
                .getId();

        List<ConsumerRecord<String, String>> records = recordsFor(skillId.toString());
        assertThat(records).hasSize(1);
        ConsumerRecord<String, String> record = records.get(0);
        assertThat(record.topic()).isEqualTo(TOPIC);
        assertThat(record.key()).isEqualTo(skillId.toString());
        assertThat((String) JsonPath.read(record.value(), "$.eventType")).isEqualTo("skill.skill.created");
        assertThat((String) JsonPath.read(record.value(), "$.payload.skillId")).isEqualTo(skillId.toString());
        assertThat((String) JsonPath.read(record.value(), "$.producer")).isEqualTo("skill-service");
    }

    private static void describeCluster(String user, String password, java.nio.file.Path truststore, String bootstrap)
            throws Exception {
        try (Admin admin =
                Admin.create(KafkaSecurityTestSupport.clientProperties(bootstrap, user, password, truststore))) {
            admin.describeCluster().nodes().get(30, TimeUnit.SECONDS);
        }
    }

    private static List<ConsumerRecord<String, String>> recordsFor(String key) {
        Map<String, Object> properties = KafkaSecurityTestSupport.clientProperties(
                bootstrap(),
                KafkaSecurityTestSupport.OBSERVER,
                KafkaSecurityTestSupport.OBSERVER_PASSWORD,
                TLS.truststore);
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, OBSERVER_GROUP);
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties)) {
            consumer.subscribe(List.of(TOPIC));
            List<ConsumerRecord<String, String>> records = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 30_000;
            while (records.isEmpty() && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (key.equals(record.key())) records.add(record);
                });
            }
            return records;
        }
    }

    private static String bootstrap() {
        return "localhost:" + kafka.getMappedPort(9092);
    }

    private static KafkaSecurityTestSupport.TlsMaterial createTls() {
        try {
            return KafkaSecurityTestSupport.tlsMaterial();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
