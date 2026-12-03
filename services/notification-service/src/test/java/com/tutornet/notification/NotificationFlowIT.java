package com.tutornet.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Real Kafka and PostgreSQL: marketplace event JSON on the topic -> consumer -> inbox -> REST. Tokens are decoded by
 * a mock whose subject is the token text, so "Bearer <uuid>" signs in as that user.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
    "platform.security.mode=JWT",
    "platform.messaging.kafka.enabled=true",
    "platform.messaging.inbox.enabled=true"
})
class NotificationFlowIT {

    private static final String TOPIC = "marketplace.events.v1";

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
        registry.add("spring.kafka.properties.security.protocol", () -> "PLAINTEXT");
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private final UUID learner = UUID.randomUUID();
    private final UUID tutor = UUID.randomUUID();
    private final UUID opportunity = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none")
                .subject(call.getArgument(0))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build());
    }

    private ResultActions call(MockHttpServletRequestBuilder request, UUID user) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + user));
    }

    /** Same JSON marketplace-service's outbox writes (contracts/events/marketplace-service/). */
    private String envelope(UUID eventId, String type, String extraPayload) {
        return """
                {"eventId":"%s","eventType":"%s","eventVersion":1,"occurredAt":"2026-11-02T08:00:00Z",
                 "producer":"marketplace-service","traceId":null,"correlationId":null,"causationId":null,
                 "payload":{"opportunityId":"%s","offerId":"%s","learnerUserId":"%s","tutorUserId":"%s"%s}}
                """.formatted(eventId, type, opportunity, UUID.randomUUID(), learner, tutor, extraPayload);
    }

    private void publish(String json) throws Exception {
        kafkaTemplate.send(TOPIC, opportunity.toString(), json).get();
    }

    private long stored(UUID user) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_user_id = ?", Long.class, user);
    }

    @Test
    void marketplaceEventsBecomeInboxNotifications() throws Exception {
        UUID created = UUID.randomUUID();
        publish("not json");
        publish(envelope(created, "marketplace.offer.created", ""));
        publish(envelope(created, "marketplace.offer.created", "")); // redelivery
        publish(envelope(UUID.randomUUID(), "marketplace.opportunity.cancelled", ""));
        publish(envelope(
                UUID.randomUUID(), "marketplace.offer.accepted", ",\"relationshipId\":\"" + UUID.randomUUID() + "\""));
        publish(envelope(UUID.randomUUID(), "marketplace.offer.rejected", ",\"reason\":\"REJECTED_BY_LEARNER\""));

        // The malformed first record went to the DLT without blocking the ones after it.
        await().atMost(Duration.ofSeconds(30)).until(() -> stored(learner) == 1 && stored(tutor) == 2);
        assertThat(deadLetters()).containsExactly("not json");

        call(get("/api/v1/notifications"), learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("OFFER_RECEIVED"))
                .andExpect(jsonPath("$[0].data.opportunityId").value(opportunity.toString()))
                .andExpect(jsonPath("$[0].readAt").doesNotExist());
        String tutorInbox = call(get("/api/v1/notifications"), tutor)
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String first = JsonPath.read(tutorInbox, "$[0].id");

        call(get("/api/v1/notifications/unread-count"), tutor)
                .andExpect(jsonPath("$.count").value(2));
        call(patch("/api/v1/notifications/" + first + "/read"), learner).andExpect(status().isNotFound());
        call(patch("/api/v1/notifications/" + first + "/read"), tutor).andExpect(status().isNoContent());
        call(patch("/api/v1/notifications/" + first + "/read"), tutor).andExpect(status().isNoContent());
        call(get("/api/v1/notifications/unread-count"), tutor)
                .andExpect(jsonPath("$.count").value(1));
        call(post("/api/v1/notifications/read-all"), tutor).andExpect(status().isNoContent());
        call(get("/api/v1/notifications/unread-count"), tutor)
                .andExpect(jsonPath("$.count").value(0));
        call(get("/api/v1/notifications/unread-count"), learner)
                .andExpect(jsonPath("$.count").value(1));

        call(get("/api/v1/notifications?size=51"), tutor).andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
    }

    /** Same JSON messaging-service's outbox writes (contracts/events/messaging-service/). Ids only, no text. */
    private long publishMessage(
            UUID eventId, UUID conversation, UUID messageId, UUID sender, UUID recipient, Instant sentAt)
            throws Exception {
        String json = """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,
                 "occurredAt":"2026-11-02T08:00:00Z","producer":"messaging-service","traceId":null,
                 "correlationId":null,"causationId":null,
                 "payload":{"conversationId":"%s","messageId":"%s","senderUserId":"%s","recipientUserId":"%s",
                            "sentAt":"%s"}}
                """.formatted(eventId, conversation, messageId, sender, recipient, sentAt);
        return kafkaTemplate
                .send("messaging.events.v1", conversation.toString(), json)
                .get()
                .getRecordMetadata()
                .offset();
    }

    private long publishMessage(UUID eventId, UUID conversation, UUID sender, UUID recipient) throws Exception {
        return publishMessage(
                eventId, conversation, UUID.randomUUID(), sender, recipient, Instant.parse("2026-11-02T08:00:00Z"));
    }

    private long chatRows(UUID user, UUID conversation) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM notifications WHERE recipient_user_id = ? AND notification_type = 'NEW_MESSAGE'"
                        + " AND payload ->> 'conversationId' = ?",
                Long.class,
                user,
                conversation.toString());
    }

    @Test
    void chatMessagesKeepOneUnreadNotificationPerConversation() throws Exception {
        UUID chat = UUID.randomUUID();
        UUID otherChat = UUID.randomUUID();
        UUID first = UUID.randomUUID();

        Instant eventTime = Instant.parse("2026-11-02T08:00:00Z");
        publishMessage(first, chat, UUID.randomUUID(), learner, tutor, eventTime);
        publishMessage(first, chat, UUID.randomUUID(), learner, tutor, eventTime); // redelivery
        publishMessage(UUID.randomUUID(), chat, UUID.randomUUID(), learner, tutor, eventTime.plusNanos(1));
        UUID last = UUID.randomUUID();
        publishMessage(last, chat, UUID.randomUUID(), learner, tutor, eventTime.plusNanos(2));
        publishMessage(UUID.randomUUID(), otherChat, UUID.randomUUID(), learner, tutor, eventTime);

        await().atMost(Duration.ofSeconds(30))
                .ignoreExceptions() // the row does not exist until the first event is consumed
                .until(() -> chatRows(tutor, otherChat) == 1
                        && last.equals(jdbc.queryForObject(
                                "SELECT source_event_id FROM notifications WHERE recipient_user_id = ?"
                                        + " AND payload ->> 'conversationId' = ?",
                                UUID.class,
                                tutor,
                                chat.toString())));
        assertThat(chatRows(tutor, chat))
                .as("three messages, one unread notification")
                .isEqualTo(1);
        assertThat(stored(learner)).as("the sender is never notified").isZero();

        String inbox = call(get("/api/v1/notifications"), tutor)
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].type").value("NEW_MESSAGE"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(inbox).doesNotContain("\"text\"");

        // Once read, the next message in that chat starts a new unread notification.
        call(post("/api/v1/notifications/read-all"), tutor).andExpect(status().isNoContent());
        publishMessage(UUID.randomUUID(), chat, learner, tutor);
        await().atMost(Duration.ofSeconds(30)).until(() -> chatRows(tutor, chat) == 2);
        call(get("/api/v1/notifications/unread-count"), tutor)
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void olderMessageReplayCannotReplaceNewerUnreadNotification() throws Exception {
        UUID chat = UUID.randomUUID();
        UUID olderEvent = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID olderMessage = UUID.randomUUID();
        UUID newerEvent = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID newerMessage = UUID.randomUUID();
        Instant olderTime = Instant.parse("2026-11-02T08:00:00.123456789Z");
        Instant newerTime = Instant.parse("2026-11-02T08:00:00.123456790Z");

        long newerOffset = publishMessage(newerEvent, chat, newerMessage, learner, tutor, newerTime);
        long olderOffset = publishMessage(olderEvent, chat, olderMessage, learner, tutor, olderTime);
        assertThat(olderOffset).isGreaterThan(newerOffset);
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            try (AdminClient admin =
                    AdminClient.create(Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
                var offsets = admin.listConsumerGroupOffsets("notification-service")
                        .partitionsToOffsetAndMetadata()
                        .get();
                var partition = offsets.keySet().stream()
                        .filter(tp -> tp.topic().equals("messaging.events.v1"))
                        .findFirst();
                return partition.isPresent() && offsets.get(partition.get()).offset() > olderOffset;
            }
        });

        assertThat(chatRows(tutor, chat)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT source_event_id FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        UUID.class,
                        tutor,
                        chat.toString()))
                .isEqualTo(newerEvent);
        assertThat(jdbc.queryForObject(
                        "SELECT payload ->> 'messageId' FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        String.class,
                        tutor,
                        chat.toString()))
                .isEqualTo(newerMessage.toString());

        UUID tiedLowerEvent = UUID.fromString("00000000-0000-0000-0000-000000000001");
        long tiedOffset = publishMessage(tiedLowerEvent, chat, UUID.randomUUID(), learner, tutor, newerTime);
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            try (AdminClient admin =
                    AdminClient.create(Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
                var offsets = admin.listConsumerGroupOffsets("notification-service")
                        .partitionsToOffsetAndMetadata()
                        .get();
                var partition = offsets.keySet().stream()
                        .filter(tp -> tp.topic().equals("messaging.events.v1"))
                        .findFirst();
                return partition.isPresent() && offsets.get(partition.get()).offset() > tiedOffset;
            }
        });
        assertThat(jdbc.queryForObject(
                        "SELECT source_event_id FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        UUID.class,
                        tutor,
                        chat.toString()))
                .isEqualTo(newerEvent);
    }

    @Test
    void replayOfRefreshedMessageAfterReadDoesNotResurfaceAsUnread() throws Exception {
        UUID chat = UUID.randomUUID();
        UUID olderEvent = UUID.randomUUID();
        UUID olderMessage = UUID.randomUUID();
        UUID newerEvent = UUID.randomUUID();
        UUID newerMessage = UUID.randomUUID();
        Instant olderTime = Instant.parse("2026-11-02T08:00:00.123456789Z");
        Instant newerTime = Instant.parse("2026-11-02T08:00:00.123456790Z");

        publishMessage(olderEvent, chat, olderMessage, learner, tutor, olderTime);
        publishMessage(newerEvent, chat, newerMessage, learner, tutor, newerTime);
        await().atMost(Duration.ofSeconds(30))
                .ignoreExceptions() // the row does not exist until the first event is consumed
                .until(() -> newerEvent.equals(jdbc.queryForObject(
                        "SELECT source_event_id FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        UUID.class,
                        tutor,
                        chat.toString())));

        call(post("/api/v1/notifications/read-all"), tutor).andExpect(status().isNoContent());
        call(get("/api/v1/notifications/unread-count"), tutor).andExpect(jsonPath("$.count").value(0));

        long replayOffset = publishMessage(olderEvent, chat, olderMessage, learner, tutor, olderTime);
        await().atMost(Duration.ofSeconds(30)).until(() -> {
            try (AdminClient admin =
                    AdminClient.create(Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
                var offsets = admin.listConsumerGroupOffsets("notification-service")
                        .partitionsToOffsetAndMetadata()
                        .get();
                var partition = offsets.keySet().stream()
                        .filter(tp -> tp.topic().equals("messaging.events.v1"))
                        .findFirst();
                return partition.isPresent() && offsets.get(partition.get()).offset() > replayOffset;
            }
        });

        assertThat(chatRows(tutor, chat)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT source_event_id FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        UUID.class,
                        tutor,
                        chat.toString()))
                .isEqualTo(newerEvent);
        assertThat(jdbc.queryForObject(
                        "SELECT read_at FROM notifications WHERE recipient_user_id = ?"
                                + " AND payload ->> 'conversationId' = ?",
                        Instant.class,
                        tutor,
                        chat.toString()))
                .isNotNull();
        call(get("/api/v1/notifications/unread-count"), tutor).andExpect(jsonPath("$.count").value(0));
    }

    private List<String> deadLetters() {
        try (var consumer = new KafkaConsumer<String, String>(
                Map.of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        kafka.getBootstrapServers(),
                        ConsumerConfig.GROUP_ID_CONFIG,
                        "dlt-check-" + UUID.randomUUID(),
                        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                        "earliest"),
                new StringDeserializer(),
                new StringDeserializer())) {
            consumer.subscribe(List.of(TOPIC + ".DLT"));
            var records = consumer.poll(Duration.ofSeconds(10));
            return java.util.stream.StreamSupport.stream(records.spliterator(), false)
                    .map(r -> r.value())
                    .toList();
        }
    }
}
