package com.tutornet.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Opt-in real-local driver. W132 supplies the running Notification service and Kafka; this test creates neither.
 * NotificationFlowIT remains component/infrastructure evidence because it uses MockMvc, mock JWTs and containers.
 */
@Tag("local-e2e")
class NotificationUpstreamE2ETest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void messagingEventCreatesOneInboxRowAndReadStatePersists() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("TUTORNET_LOCAL_E2E")));
        String baseUrl = required("NOTIFICATION_BASE_URL");
        String bootstrap = required("LOCAL_KAFKA_BOOTSTRAP_SERVERS");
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

        try (var producer = new KafkaProducer<String, String>(producerProperties(bootstrap))) {
            producer.send(new ProducerRecord<>("messaging.events.v1", conversation.toString(), event)).get(10, TimeUnit.SECONDS);
            producer.send(new ProducerRecord<>("messaging.events.v1", conversation.toString(), event)).get(10, TimeUnit.SECONDS);
        }

        JsonNode inbox = awaitNotifications(baseUrl, jwt, conversation);
        long matches = 0;
        String notificationId = null;
        for (JsonNode item : inbox) {
            if (conversation.toString().equals(item.path("data").path("conversationId").asText())) {
                matches++;
                notificationId = item.path("id").asText();
                assertThat(item.path("readAt").isMissingNode() || item.path("readAt").isNull()).isTrue();
            }
        }
        assertThat(matches).as("duplicate event must produce one inbox row").isEqualTo(1);

        HttpResponse<String> read = request(baseUrl + "/api/v1/notifications/" + notificationId + "/read", jwt, "PATCH");
        assertThat(read.statusCode()).isEqualTo(204);
        JsonNode afterRead = getNotifications(baseUrl, jwt);
        JsonNode persisted = findById(afterRead, notificationId);
        assertThat(persisted.path("readAt").isTextual()).isTrue();
    }

    private static JsonNode awaitNotifications(String baseUrl, String jwt, UUID conversation) throws Exception {
        Instant deadline = Instant.now().plusSeconds(30);
        JsonNode latest;
        do {
            latest = getNotifications(baseUrl, jwt);
            for (JsonNode item : latest) {
                if (conversation.toString().equals(item.path("data").path("conversationId").asText())) return latest;
            }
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
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + jwt)
                .method(method, HttpRequest.BodyPublishers.noBody())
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

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " is required for local E2E");
        return value;
    }
}
