package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import com.tutornet.marketplace.application.port.in.OfferServicePort;
import com.tutornet.marketplace.application.port.in.OpportunityServicePort;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TimePreference;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLHandshakeException;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.SaslAuthenticationException;
import org.apache.kafka.common.errors.TopicAuthorizationException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@Import(MarketplaceTestQuota.class)
@SpringBootTest(properties = {"platform.messaging.kafka.enabled=true", "platform.messaging.outbox.poll-interval=200"})
class MarketplaceKafkaSecurityIT {
    @Autowired
    private MarketplaceTestQuota quota;

    static final String TOPIC = "marketplace.events.v1";
    static final String GROUP = "marketplace-security-observer-" + UUID.randomUUID();
    static KafkaSecurityTestSupport.TlsMaterial TLS;
    static KafkaSecurityTestSupport.SecureKafkaContainer KAFKA;
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

    static {
        try {
            TLS = KafkaSecurityTestSupport.tlsMaterial();
            KAFKA = new KafkaSecurityTestSupport.SecureKafkaContainer(TLS, TOPIC);
            POSTGRES.start();
            KAFKA.start();
        } catch (Throwable e) {
            cleanupResources(e);
            throw new ExceptionInInitializerError(e);
        }
    }

    @AfterAll
    static void cleanup() throws Exception {
        Throwable failure = null;
        try {
            if (KAFKA != null && KAFKA.isRunning()) {
                KAFKA.stop();
            }
        } catch (Throwable cleanupFailure) {
            failure = cleanupFailure;
        }
        try {
            if (POSTGRES.isRunning()) {
                POSTGRES.stop();
            }
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        try {
            if (TLS != null) {
                TLS.close();
            }
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure != null) {
            rethrow(failure);
        }
    }

    private static void cleanupResources(Throwable failure) {
        try {
            if (KAFKA != null && KAFKA.isRunning()) {
                KAFKA.stop();
            }
        } catch (Throwable cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
        try {
            if (POSTGRES.isRunning()) {
                POSTGRES.stop();
            }
        } catch (Throwable cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
        try {
            if (TLS != null) {
                TLS.close();
            }
        } catch (Throwable cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    private static Throwable appendFailure(Throwable failure, Throwable additional) {
        if (failure == null) {
            return additional;
        }
        failure.addSuppressed(additional);
        return failure;
    }

    private static void rethrow(Throwable failure) throws Exception {
        if (failure instanceof Exception exception) {
            throw exception;
        }
        if (failure instanceof Error error) {
            throw error;
        }
        throw new RuntimeException(failure);
    }

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        r.add("spring.kafka.properties.security.protocol", () -> "SASL_SSL");
        r.add("spring.kafka.properties.sasl.mechanism", () -> "SCRAM-SHA-256");
        r.add(
                "spring.kafka.properties.sasl.jaas.config",
                () -> KafkaSecurityTestSupport.jaas(
                        KafkaSecurityTestSupport.PUBLISHER, KafkaSecurityTestSupport.PUBLISHER_PASSWORD));
        r.add("spring.kafka.properties.ssl.truststore.location", () -> TLS.truststore.toString());
        r.add("spring.kafka.properties.ssl.truststore.password", () -> KafkaSecurityTestSupport.STORE_PASSWORD);
        r.add("spring.kafka.properties.ssl.truststore.type", () -> "PKCS12");
        r.add("spring.kafka.properties.ssl.endpoint.identification.algorithm", () -> "HTTPS");
    }

    @Autowired
    OpportunityServicePort opportunities;

    @Autowired
    OfferServicePort offers;

    @Test
    void validScramCredentialsEstablishTrustedTlsConnection() throws Exception {
        try (Admin a = Admin.create(KafkaSecurityTestSupport.clientProperties(
                KAFKA.getBootstrapServers(),
                KafkaSecurityTestSupport.PUBLISHER,
                KafkaSecurityTestSupport.PUBLISHER_PASSWORD,
                TLS.truststore))) {
            assertThat(a.describeCluster().nodes().get()).isNotEmpty();
        }
    }

    @Test
    void invalidTrustCertificateIsRejected() {
        Map<String, Object> p = KafkaSecurityTestSupport.clientProperties(
                KAFKA.getBootstrapServers(),
                KafkaSecurityTestSupport.PUBLISHER,
                KafkaSecurityTestSupport.PUBLISHER_PASSWORD,
                TLS.wrongTruststore);
        try (Admin a = Admin.create(p)) {
            assertAdminFailure(a, SSLHandshakeException.class);
        }
    }

    @Test
    void invalidHostnameIsRejected() {
        Map<String, Object> p = KafkaSecurityTestSupport.clientProperties(
                "127.0.0.1:" + KAFKA.getMappedPort(9092),
                KafkaSecurityTestSupport.PUBLISHER,
                KafkaSecurityTestSupport.PUBLISHER_PASSWORD,
                TLS.truststore);
        try (Admin a = Admin.create(p)) {
            assertAdminFailure(a, SSLHandshakeException.class);
        }
    }

    @Test
    void invalidScramPasswordIsRejected() {
        Map<String, Object> p = KafkaSecurityTestSupport.clientProperties(
                KAFKA.getBootstrapServers(), KafkaSecurityTestSupport.PUBLISHER, "wrong", TLS.truststore);
        try (Admin a = Admin.create(p)) {
            assertThatThrownBy(() -> a.describeCluster().nodes().get())
                    .hasRootCauseInstanceOf(SaslAuthenticationException.class);
        } catch (Exception e) {
            KafkaSecurityTestSupport.assertCause(e, SaslAuthenticationException.class);
        }
    }

    @Test
    void anonymousClientCannotAuthenticateToClientListener() {
        assertThatThrownBy(() -> {
                    try (Admin admin = Admin.create(KafkaSecurityTestSupport.anonymousClientProperties(
                            KAFKA.getBootstrapServers(), TLS.truststore))) {
                        admin.describeCluster().nodes().get(30, TimeUnit.SECONDS);
                    }
                })
                .satisfies(failure -> KafkaSecurityTestSupport.assertCause(failure, SaslAuthenticationException.class));
    }

    @Test
    void anonymousClientCannotPublishToProtectedTopic() {
        Map<String, Object> properties =
                KafkaSecurityTestSupport.anonymousClientProperties(KAFKA.getBootstrapServers(), TLS.truststore);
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
        assertThatThrownBy(() -> KAFKA.getMappedPort(9094)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unauthorizedWriterReceivesTopicAuthorizationException() {
        Map<String, Object> p = KafkaSecurityTestSupport.clientProperties(
                KAFKA.getBootstrapServers(),
                KafkaSecurityTestSupport.UNAUTHORIZED,
                KafkaSecurityTestSupport.UNAUTHORIZED_PASSWORD,
                TLS.truststore);
        p.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        p.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(p)) {
            assertThatThrownBy(() -> producer.send(new ProducerRecord<>(TOPIC, "denied", "denied"))
                            .get())
                    .hasRootCauseInstanceOf(TopicAuthorizationException.class);
        } catch (Exception e) {
            KafkaSecurityTestSupport.assertCause(e, TopicAuthorizationException.class);
        }
    }

    @Test
    void realMarketplaceOutboxPublishesThroughAuthenticatedPublisher() {
        UUID learner = UUID.randomUUID(), tutor = UUID.randomUUID();
        UUID opportunity = opportunities.create(learner, details()).id();
        UUID offer = offers.submit(tutor, opportunity, "Hello").id();
        assertThat(quota.consumedFor(learner, "MARKETPLACE_REQUEST", opportunity))
                .isTrue();
        assertThat(quota.consumedFor(tutor, "MARKETPLACE_OFFER", offer)).isTrue();
        var r = firstRecord(opportunity);
        assertThat(r.key()).isEqualTo(opportunity.toString());
        assertThat((String) JsonPath.read(r.value(), "$.eventType")).isEqualTo("marketplace.offer.created");
        assertThat((String) JsonPath.read(r.value(), "$.producer")).isEqualTo("marketplace-service");
        assertThat((String) JsonPath.read(r.value(), "$.payload.offerId")).isEqualTo(offer.toString());
    }

    private static void assertAdminFailure(Admin admin, Class<? extends Throwable> expectedCause) {
        try {
            admin.describeCluster().nodes().get();
            throw new AssertionError("The secured broker accepted an invalid client connection");
        } catch (Exception e) {
            KafkaSecurityTestSupport.assertCause(e, expectedCause);
        }
    }

    private static OpportunityDetails details() {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Grade 10 maths",
                "Algebra help",
                OpportunityDetails.TeachingMode.ONLINE,
                null,
                null,
                "Google Meet",
                null,
                null,
                new BigDecimal("150000.00"),
                OpportunityDetails.FeeUnit.SESSION,
                false,
                null,
                Set.of(new TimePreference(DayOfWeek.MONDAY, LocalTime.of(18, 0), LocalTime.of(20, 0))));
    }

    private static org.apache.kafka.clients.consumer.ConsumerRecord<String, String> firstRecord(UUID id) {
        try (var c = new KafkaConsumer<String, String>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        KAFKA.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        GROUP,
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest",
                        "security.protocol",
                        "SASL_SSL",
                        "sasl.mechanism",
                        "SCRAM-SHA-256",
                        "sasl.jaas.config",
                        KafkaSecurityTestSupport.jaas(
                                KafkaSecurityTestSupport.OBSERVER, KafkaSecurityTestSupport.OBSERVER_PASSWORD),
                        "ssl.truststore.location",
                        TLS.truststore.toString(),
                        "ssl.truststore.password",
                        KafkaSecurityTestSupport.STORE_PASSWORD,
                        "ssl.truststore.type",
                        "PKCS12",
                        "ssl.endpoint.identification.algorithm",
                        "HTTPS"),
                new StringDeserializer(),
                new StringDeserializer())) {
            c.subscribe(List.of(TOPIC));
            List<org.apache.kafka.clients.consumer.ConsumerRecord<String, String>> seen = new ArrayList<>();
            long end = System.currentTimeMillis() + 30000;
            while (seen.isEmpty() && System.currentTimeMillis() < end)
                c.poll(Duration.ofMillis(500)).forEach(x -> {
                    if (id.toString().equals(JsonPath.read(x.value(), "$.payload.opportunityId"))) seen.add(x);
                });
            assertThat(seen).isNotEmpty();
            return seen.get(0);
        }
    }
}
