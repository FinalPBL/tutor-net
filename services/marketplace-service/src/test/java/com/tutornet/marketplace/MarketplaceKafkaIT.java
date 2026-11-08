package com.tutornet.marketplace;

import static org.assertj.core.api.Assertions.assertThat;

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
@SpringBootTest(properties = {"platform.messaging.kafka.enabled=true", "platform.messaging.outbox.poll-interval=200"})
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
    void offerCreatedReachesKafka() {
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

        ConsumerRecord<String, String> record = firstRecord("marketplace.events.v1");
        assertThat(record.key()).isEqualTo(opportunityId.toString());
        String json = record.value();
        assertThat((String) JsonPath.read(json, "$.eventType")).isEqualTo("marketplace.offer.created");
        assertThat((String) JsonPath.read(json, "$.producer")).isEqualTo("marketplace-service");
        assertThat((String) JsonPath.read(json, "$.payload.offerId")).isEqualTo(offerId.toString());
        assertThat((String) JsonPath.read(json, "$.payload.learnerUserId")).isEqualTo(learner.toString());
        assertThat((String) JsonPath.read(json, "$.payload.tutorUserId")).isEqualTo(tutor.toString());
    }

    private static ConsumerRecord<String, String> firstRecord(String topic) {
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
                consumer.poll(Duration.ofMillis(500)).forEach(seen::add);
            }
            assertThat(seen).as("an event on " + topic).isNotEmpty();
            return seen.get(0);
        }
    }
}
