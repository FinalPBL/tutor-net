package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.tutornet.marketplace.application.port.in.OfferServicePort;
import com.tutornet.marketplace.application.port.in.OpportunityServicePort;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TimePreference;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/** With Kafka enabled the service starts and the outbox delivers events to marketplace.events.v1. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "platform.messaging.kafka.enabled=true",
            "platform.messaging.outbox.poll-interval=200",
            "spring.kafka.properties.security.protocol=PLAINTEXT"
        })
class MarketplaceKafkaIT {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private OpportunityServicePort opportunities;

    @Autowired
    private OfferServicePort offers;

    @Test
    void offerCreatedReachesKafka() throws Exception {
        UUID learner = UUID.randomUUID();
        UUID tutor = UUID.randomUUID();
        var details = new OpportunityDetails(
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
        UUID opportunityId = opportunities.create(learner, details).id();
        UUID offerId = offers.submit(tutor, opportunityId, "Hello").id();

        List<ConsumerRecord<String, String>> records = recordsFor(opportunityId, 2);
        String created = records.get(0).value();
        assertThat(records.get(0).key()).isEqualTo(opportunityId.toString());
        assertThat((String) JsonPath.read(created, "$.eventType")).isEqualTo("marketplace.opportunity.created");
        assertThat((String) JsonPath.read(created, "$.payload.status")).isEqualTo("OPEN");
        assertThat((String) JsonPath.read(created, "$.payload.title")).isEqualTo("Grade 10 maths");
        assertThat((String) JsonPath.read(created, "$.payload.teachingMode")).isEqualTo("ONLINE");
        assertThat((String) JsonPath.read(created, "$.payload.feeUnit")).isEqualTo("SESSION");
        assertThat(JsonPath.<Object>read(created, "$.payload")).asString().doesNotContain("province");
        assertMatchesContract(created, "marketplace.opportunity.created.v1.json");

        ConsumerRecord<String, String> record = records.get(1);
        assertThat(record.key()).isEqualTo(opportunityId.toString());
        String json = record.value();
        assertThat((String) JsonPath.read(json, "$.eventType")).isEqualTo("marketplace.offer.created");
        assertThat((String) JsonPath.read(json, "$.producer")).isEqualTo("marketplace-service");
        assertThat((String) JsonPath.read(json, "$.payload.offerId")).isEqualTo(offerId.toString());
        assertThat((String) JsonPath.read(json, "$.payload.learnerUserId")).isEqualTo(learner.toString());
        assertThat((String) JsonPath.read(json, "$.payload.tutorUserId")).isEqualTo(tutor.toString());
    }

    @Test
    void acceptingOfferRejectsOtherPendingOffersBeforeAcceptedEvent() {
        UUID learner = UUID.randomUUID();
        UUID firstTutor = UUID.randomUUID();
        UUID secondTutor = UUID.randomUUID();
        UUID opportunityId = createOpportunity(learner);
        UUID firstOffer = offers.submit(firstTutor, opportunityId, "first").id();
        UUID secondOffer = offers.submit(secondTutor, opportunityId, "second").id();

        UUID relationshipId = offers.accept(learner, firstOffer).id();
        List<ConsumerRecord<String, String>> records = recordsFor(opportunityId, 5);
        assertThat(records)
                .extracting(record -> (String) JsonPath.read(record.value(), "$.eventType"))
                .containsExactly(
                        "marketplace.opportunity.created",
                        "marketplace.offer.created",
                        "marketplace.offer.created",
                        "marketplace.offer.rejected",
                        "marketplace.offer.accepted");
        assertThat((String) JsonPath.read(records.get(3).value(), "$.payload.offerId"))
                .isEqualTo(secondOffer.toString());
        assertThat((String) JsonPath.read(records.get(3).value(), "$.payload.reason"))
                .isEqualTo("OTHER_OFFER_ACCEPTED");
        assertThat((String) JsonPath.read(records.get(4).value(), "$.payload.relationshipId"))
                .isEqualTo(relationshipId.toString());
        assertThat(records).allSatisfy(record -> assertThat(record.key()).isEqualTo(opportunityId.toString()));
    }

    @Test
    void rejectingOfferEmitsLearnerReason() {
        UUID learner = UUID.randomUUID();
        UUID opportunityId = createOpportunity(learner);
        UUID offerId = offers.submit(UUID.randomUUID(), opportunityId, "no").id();

        offers.reject(learner, offerId);
        List<ConsumerRecord<String, String>> records = recordsFor(opportunityId, 3);
        assertThat(records)
                .extracting(record -> (String) JsonPath.read(record.value(), "$.eventType"))
                .containsExactly(
                        "marketplace.opportunity.created", "marketplace.offer.created", "marketplace.offer.rejected");
        assertThat((String) JsonPath.read(records.get(2).value(), "$.payload.reason"))
                .isEqualTo("REJECTED_BY_LEARNER");
    }

    @Test
    void cancellingOpportunityRejectsAllPendingOffersBeforeCancellation() {
        UUID learner = UUID.randomUUID();
        UUID opportunityId = createOpportunity(learner);
        offers.submit(UUID.randomUUID(), opportunityId, "one");
        offers.submit(UUID.randomUUID(), opportunityId, "two");

        opportunities.cancel(learner, opportunityId);
        List<ConsumerRecord<String, String>> records = recordsFor(opportunityId, 6);
        assertThat(records)
                .extracting(record -> (String) JsonPath.read(record.value(), "$.eventType"))
                .containsExactly(
                        "marketplace.opportunity.created",
                        "marketplace.offer.created",
                        "marketplace.offer.created",
                        "marketplace.offer.rejected",
                        "marketplace.offer.rejected",
                        "marketplace.opportunity.cancelled");
        assertThat(records.subList(3, 5))
                .allSatisfy(record -> assertThat((String) JsonPath.read(record.value(), "$.payload.reason"))
                        .isEqualTo("REQUEST_CANCELLED"));
    }

    private UUID createOpportunity(UUID learner) {
        return opportunities.create(learner, details()).id();
    }

    @Test
    void editingOpportunityEmitsUpdatedSnapshot() throws Exception {
        UUID learner = UUID.randomUUID();
        UUID opportunityId = opportunities.create(learner, details()).id();
        OpportunityDetails edited = new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Grade 11 maths",
                null,
                OpportunityDetails.TeachingMode.BOTH,
                "Da Nang",
                "Hai Chau",
                "Zoom",
                2,
                null,
                null,
                null,
                true,
                null,
                Set.of());
        opportunities.update(learner, opportunityId, edited);

        List<ConsumerRecord<String, String>> records = recordsFor(opportunityId, 2);
        String updated = records.get(1).value();
        assertThat((String) JsonPath.read(updated, "$.eventType")).isEqualTo("marketplace.opportunity.updated");
        assertThat((String) JsonPath.read(updated, "$.payload.title")).isEqualTo("Grade 11 maths");
        assertThat((String) JsonPath.read(updated, "$.payload.teachingMode")).isEqualTo("BOTH");
        assertThat((String) JsonPath.read(updated, "$.payload.district")).isEqualTo("Hai Chau");
        assertThat((Boolean) JsonPath.read(updated, "$.payload.feeNegotiable")).isTrue();
        assertMatchesContract(updated, "marketplace.opportunity.updated.v1.json");
    }

    /** The message actually published must satisfy the contract in contracts/events/marketplace-service/. */
    private static void assertMatchesContract(String event, String schemaFile) throws Exception {
        var json = new ObjectMapper();
        var schema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
                .getSchema(json.readTree(Path.of("..", "..", "contracts", "events", "marketplace-service", schemaFile)
                        .toFile()));
        assertThat(schema.validate(json.readTree(event))).as(schemaFile).isEmpty();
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

    private static ConsumerRecord<String, String> firstRecord(String topic, UUID opportunityId) {
        try (var consumer = new KafkaConsumer<String, String>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        kafka.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        "test-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest"),
                new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> seen = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 30_000;
            while (seen.isEmpty() && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (opportunityId.toString().equals(JsonPath.read(record.value(), "$.payload.opportunityId"))) {
                        seen.add(record);
                    }
                });
            }
            assertThat(seen).as("an event on " + topic).isNotEmpty();
            return seen.get(0);
        }
    }

    private static List<ConsumerRecord<String, String>> recordsFor(UUID opportunityId, int expected) {
        try (var consumer = new KafkaConsumer<String, String>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        kafka.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        "marketplace-test-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest"),
                new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of("marketplace.events.v1"));
            List<ConsumerRecord<String, String>> seen = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 30_000;
            while (seen.size() < expected && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (opportunityId.toString().equals(JsonPath.read(record.value(), "$.payload.opportunityId"))) {
                        seen.add(record);
                    }
                });
            }
            assertThat(seen).as("events for " + opportunityId).hasSize(expected);
            return seen;
        }
    }
}
