package com.tutornet.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Opt-in real-local driver. W132 supplies the running Notification service and Kafka; this test creates neither.
 * NotificationFlowIT remains component/infrastructure evidence because it uses MockMvc, mock JWTs and containers.
 */
@Tag("local-e2e")
class NotificationUpstreamE2ETest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void rejectsRemoteRuntimeAddresses() {
        assertThat(loopbackBaseUrl("http://127.0.0.1:8080/")).isEqualTo("http://127.0.0.1:8080");
        assertThatIllegalArgumentException().isThrownBy(() -> loopbackBaseUrl("https://example.test"));
        assertThatIllegalArgumentException().isThrownBy(() -> loopbackBootstrap("localhost:9092,example.test:9092"));
    }

    @Test
    void matchesOnlyTheExpectedChatMessage() {
        UUID conversation = UUID.randomUUID();
        UUID message = UUID.randomUUID();
        JsonNode inbox = JSON.readTree("""
                [
                  {"id":"older","type":"NEW_MESSAGE","data":{"conversationId":"%s","messageId":"%s"}},
                  {"id":"expected","type":"NEW_MESSAGE","data":{"conversationId":"%s","messageId":"%s"}}
                ]
                """.formatted(conversation, UUID.randomUUID(), conversation, message));
        assertThat(matchingMessages(inbox, conversation, message))
                .extracting(item -> item.path("id").asText())
                .containsExactly("expected");
    }

    @Test
    void directKafkaEventCreatesOneInboxRowAndReadStatePersists() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("TUTORNET_LOCAL_E2E")));
        String baseUrl = loopbackBaseUrl(required("NOTIFICATION_BASE_URL"));
        String bootstrap = loopbackBootstrap(required("LOCAL_KAFKA_BOOTSTRAP_SERVERS"));
        String jwt = required("LOCAL_E2E_NOTIFICATION_JWT");
        UUID recipient = UUID.fromString(required("LOCAL_E2E_NOTIFICATION_RECIPIENT_ID"));
        UUID sender = UUID.fromString(required("LOCAL_E2E_NOTIFICATION_SENDER_ID"));
        UUID conversation = UUID.fromString(required("LOCAL_E2E_NOTIFICATION_CONVERSATION_ID"));
        UUID eventId = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        String event = """
                {"eventId":"%s","eventType":"messaging.message.sent","eventVersion":1,
                 "occurredAt":"%s","producer":"messaging-service","traceId":null,"correlationId":null,
                 "causationId":null,"payload":{"conversationId":"%s","messageId":"%s",
                 "senderUserId":"%s","recipientUserId":"%s","sentAt":"%s"}}
                """.formatted(eventId, Instant.now(), conversation, messageId, sender, recipient, Instant.now());

        RecordMetadata replay;
        try (var producer = new KafkaProducer<String, String>(producerProperties(bootstrap))) {
            RecordMetadata first = producer.send(
                            new ProducerRecord<>("messaging.events.v1", conversation.toString(), event))
                    .get(10, TimeUnit.SECONDS);
            replay = producer.send(
                            new ProducerRecord<>(first.topic(), first.partition(), conversation.toString(), event))
                    .get(10, TimeUnit.SECONDS);
        }

        awaitReplayCommit(bootstrap, replay);
        List<JsonNode> inbox = matchingMessages(getNotifications(baseUrl, jwt), conversation, messageId);
        assertThat(inbox).as("duplicate event must produce one inbox item").hasSize(1);
        JsonNode item = inbox.getFirst();
        String notificationId = item.path("id").asText();
        assertThat(item.path("readAt").isMissingNode() || item.path("readAt").isNull())
                .isTrue();

        HttpResponse<String> read =
                request(baseUrl + "/api/v1/notifications/" + notificationId + "/read", jwt, "PATCH");
        assertThat(read.statusCode()).isEqualTo(204);
        JsonNode afterRead = getNotifications(baseUrl, jwt);
        JsonNode persisted = findById(afterRead, notificationId);
        assertThat(persisted.path("readAt").isTextual()).isTrue();
    }

    @Test
    void messagingRestSendProducesNotificationThroughTheRealChain() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("TUTORNET_LOCAL_E2E")));
        String notificationUrl = loopbackBaseUrl(required("NOTIFICATION_BASE_URL"));
        String messagingUrl = loopbackBaseUrl(required("MESSAGING_BASE_URL"));
        String notificationJwt = required("LOCAL_E2E_NOTIFICATION_JWT");
        String messagingJwt = required("LOCAL_E2E_MESSAGING_JWT");
        UUID conversation = UUID.fromString(required("LOCAL_E2E_MESSAGING_CONVERSATION_ID"));
        UUID messageId = UUID.fromString(required("LOCAL_E2E_MESSAGING_MESSAGE_ID"));
        String sendBody = "{\"messageId\":\"" + messageId + "\",\"text\":\"local e2e message\"}";

        HttpResponse<String> send = requestJson(
                messagingUrl + "/api/v1/conversations/" + conversation + "/messages", messagingJwt, "POST", sendBody);
        assertThat(send.statusCode()).isIn(200, 201);
        JsonNode sent = JSON.readTree(send.body());
        assertThat(sent.path("messageId").asText()).isEqualTo(messageId.toString());

        assertThat(awaitNotifications(notificationUrl, notificationJwt, conversation, messageId))
                .hasSize(1);
    }

    private static List<JsonNode> matchingMessages(JsonNode inbox, UUID conversation, UUID messageId) {
        List<JsonNode> matches = new ArrayList<>();
        for (JsonNode item : inbox) {
            if ("NEW_MESSAGE".equals(item.path("type").asText())
                    && conversation
                            .toString()
                            .equals(item.path("data").path("conversationId").asText())
                    && messageId
                            .toString()
                            .equals(item.path("data").path("messageId").asText())) {
                matches.add(item);
            }
        }
        return matches;
    }

    private static void awaitReplayCommit(String bootstrap, RecordMetadata replay) throws Exception {
        // Both deliveries share this partition. The dedicated local Notification runtime uses its default group.
        TopicPartition partition = new TopicPartition(replay.topic(), replay.partition());
        try (var admin = AdminClient.create(Map.of("bootstrap.servers", bootstrap))) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
            do {
                var offsets = admin.listConsumerGroupOffsets("notification-service")
                        .partitionsToOffsetAndMetadata()
                        .get(5, TimeUnit.SECONDS);
                var committed = offsets.get(partition);
                if (committed != null && committed.offset() > replay.offset()) return;
                Thread.sleep(500);
            } while (System.nanoTime() < deadline);
        }
        throw new AssertionError(
                "notification-service did not commit past replay offset " + replay.offset() + " on " + partition);
    }

    private static List<JsonNode> awaitNotifications(String baseUrl, String jwt, UUID conversation, UUID messageId)
            throws Exception {
        Instant deadline = Instant.now().plusSeconds(30);
        do {
            List<JsonNode> matches = matchingMessages(getNotifications(baseUrl, jwt), conversation, messageId);
            if (!matches.isEmpty()) return matches;
            Thread.sleep(500);
        } while (Instant.now().isBefore(deadline));
        throw new AssertionError("local notification event was not observed");
    }

    private static JsonNode getNotifications(String baseUrl, String jwt) throws Exception {
        HttpResponse<String> response = request(baseUrl + "/api/v1/notifications", jwt, "GET");
        assertThat(response.statusCode()).isEqualTo(200);
        return JSON.readTree(response.body());
    }

    private static JsonNode findById(JsonNode items, String id) {
        for (JsonNode item : items) if (id.equals(item.path("id").asText())) return item;
        throw new AssertionError("notification disappeared from local inbox");
    }

    private static HttpResponse<String> request(String url, String jwt, String method) throws Exception {
        return requestJson(url, jwt, method, null);
    }

    private static HttpResponse<String> requestJson(String url, String jwt, String method, String body)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + jwt)
                .header("Content-Type", "application/json")
                .method(
                        method,
                        body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static Properties producerProperties(String bootstrap) {
        Properties properties = new Properties();
        properties.put("bootstrap.servers", bootstrap);
        properties.put("key.serializer", StringSerializer.class.getName());
        properties.put("value.serializer", StringSerializer.class.getName());
        properties.put("acks", "all");
        return properties;
    }

    private static String loopbackBaseUrl(String value) {
        URI uri = URI.create(value);
        if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                || !isLoopback(uri.getHost())
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
            throw new IllegalArgumentException("Local E2E HTTP base URL must be a loopback origin");
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static String loopbackBootstrap(String value) {
        for (String address : value.split(",", -1)) {
            URI uri = URI.create("tcp://" + address.trim());
            if (!isLoopback(uri.getHost())
                    || uri.getPort() < 1
                    || uri.getPort() > 65535
                    || !uri.getRawAuthority().equals(uri.getHost() + ":" + uri.getPort())) {
                throw new IllegalArgumentException(
                        "Local E2E Kafka bootstrap must contain only loopback host:port pairs");
            }
            if (!uri.getPath().isEmpty() || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalArgumentException(
                        "Local E2E Kafka bootstrap must contain only loopback host:port pairs");
            }
        }
        return value;
    }

    private static boolean isLoopback(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " is required for local E2E");
        return value;
    }
}
