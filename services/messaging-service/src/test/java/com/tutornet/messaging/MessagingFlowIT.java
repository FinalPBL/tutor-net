package com.tutornet.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.google.firebase.FirebaseApp;
import com.google.firebase.cloud.FirestoreClient;
import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.gcloud.FirestoreEmulatorContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Real PostgreSQL and Firestore emulator; Marketplace is a JDK HTTP stub. Tokens are decoded by a mock whose
 * subject is the token text, so "Bearer <uuid>" signs in as that user. Firebase uses a throwaway service account,
 * so custom tokens are signed locally.
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"platform.security.mode=JWT", "messaging.firebase.enabled=true"})
class MessagingFlowIT {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final FirestoreEmulatorContainer firestore = new FirestoreEmulatorContainer(
            DockerImageName.parse("gcr.io/google.com/cloudsdktool/google-cloud-cli:emulators"));

    /** Pairs Marketplace says may chat, as "a|b" with a < b. */
    static final Set<String> eligiblePairs = ConcurrentHashMap.newKeySet();

    static final AtomicBoolean marketplaceDown = new AtomicBoolean();
    static final List<String> forwardedAuth = new java.util.concurrent.CopyOnWriteArrayList<>();
    static final HttpServer marketplace = startMarketplaceStub();

    @DynamicPropertySource
    static void infrastructure(DynamicPropertyRegistry registry) throws Exception {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add(
                "messaging.marketplace-base-url",
                () -> "http://localhost:" + marketplace.getAddress().getPort());
        registry.add("messaging.firebase.project-id", () -> "demo-tutornet");
        registry.add("messaging.firebase.firestore-emulator-host", firestore::getEmulatorEndpoint);
        registry.add("messaging.firebase.credentials-file", MessagingFlowIT::throwawayServiceAccount);
    }

    @AfterAll
    static void stopStub() {
        marketplace.stop(0);
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FirebaseApp firebaseApp;

    private MockMvc mvc;
    private final UUID learner = UUID.randomUUID();
    private final UUID tutor = UUID.randomUUID();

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
        marketplaceDown.set(false);
    }

    @Test
    void matchedUsersShareOneConversationBackedByAFirestoreRoom() throws Exception {
        allowChat(learner, tutor);

        String body = open(learner, tutor)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.peerUserId").value(tutor.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = JsonPath.read(body, "$.id");
        assertThat(forwardedAuth).contains("Bearer " + learner);

        // The other side opening it gets the same conversation, not a second one.
        open(tutor, learner)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));
        assertThat(rows(learner)).isEqualTo(1);

        var room = FirestoreClient.getFirestore(firebaseApp)
                .collection("conversations")
                .document(id)
                .get()
                .get();
        assertThat(room.get("members")).asList().containsExactlyInAnyOrder(learner.toString(), tutor.toString());

        call(get("/api/v1/conversations"), tutor)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].peerUserId").value(learner.toString()));
    }

    @Test
    void strangersCannotOpenAConversation() throws Exception {
        open(learner, UUID.randomUUID()).andExpect(status().isForbidden());
        assertThat(rows(learner)).isZero();
    }

    @Test
    void marketplaceOutageRefusesInsteadOfAllowing() throws Exception {
        allowChat(learner, tutor);
        marketplaceDown.set(true);
        open(learner, tutor).andExpect(status().isServiceUnavailable());
        assertThat(rows(learner)).isZero();
    }

    @Test
    void cannotChatWithYourselfOrWithoutAPeer() throws Exception {
        open(learner, learner).andExpect(status().isUnprocessableContent());
        call(
                        post("/api/v1/conversations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"),
                        learner)
                .andExpect(status().isBadRequest());
        call(get("/api/v1/conversations"), null).andExpect(status().isUnauthorized());
    }

    @Test
    void chatTokenSignsTheCallerIntoFirebase() throws Exception {
        String body = call(post("/api/v1/chat-token"), learner)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String[] jwt = JsonPath.<String>read(body, "$.token").split("\\.");
        assertThat(jwt).hasSize(3);
        String claims = new String(Base64.getUrlDecoder().decode(jwt[1]), StandardCharsets.UTF_8);
        assertThat(JsonPath.<String>read(claims, "$.uid")).isEqualTo(learner.toString());
    }

    @Test
    void sentMessagesAreStoredOnceAndAnnouncedToTheOtherMemberWithoutText() throws Exception {
        allowChat(learner, tutor);
        String id = JsonPath.read(open(learner, tutor).andReturn().getResponse().getContentAsString(), "$.id");
        UUID messageId = UUID.randomUUID();

        send(learner, id, messageId, "Xin chào thầy")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(messageId.toString()))
                .andExpect(jsonPath("$.conversationId").value(id))
                .andExpect(jsonPath("$.senderUserId").value(learner.toString()));

        var stored = FirestoreClient.getFirestore(firebaseApp)
                .collection("conversations")
                .document(id)
                .collection("messages")
                .document(messageId.toString())
                .get()
                .get();
        assertThat(stored.getString("text")).isEqualTo("Xin chào thầy");
        assertThat(stored.getString("senderId")).isEqualTo(learner.toString());

        // A retry of the same send (same messageId) is answered 200 and stores/announces nothing new.
        send(learner, id, messageId, "Xin chào thầy").andExpect(status().isOk());

        List<String> events = outboxEvents(id);
        assertThat(events).hasSize(1);
        String event = events.get(0);
        assertThat(JsonPath.<String>read(event, "$.eventType")).isEqualTo("messaging.message.sent");
        assertThat(JsonPath.<String>read(event, "$.payload.messageId")).isEqualTo(messageId.toString());
        assertThat(JsonPath.<String>read(event, "$.payload.senderUserId")).isEqualTo(learner.toString());
        assertThat(JsonPath.<String>read(event, "$.payload.recipientUserId")).isEqualTo(tutor.toString());
        assertThat(event).as("the text stays in Firestore").doesNotContain("Xin chào");
    }

    @Test
    void onlyMembersSendValidMessagesToExistingConversations() throws Exception {
        allowChat(learner, tutor);
        String id = JsonPath.read(open(learner, tutor).andReturn().getResponse().getContentAsString(), "$.id");

        send(UUID.randomUUID(), id, UUID.randomUUID(), "hi").andExpect(status().isForbidden());
        send(learner, UUID.randomUUID().toString(), UUID.randomUUID(), "hi").andExpect(status().isNotFound());
        send(learner, id, UUID.randomUUID(), "   ").andExpect(status().isUnprocessableContent());
        send(learner, id, UUID.randomUUID(), "x".repeat(4001)).andExpect(status().isUnprocessableContent());
        assertThat(outboxEvents(id)).isEmpty();
    }

    private ResultActions send(UUID user, String conversationId, UUID messageId, String text) throws Exception {
        String json = "{\"messageId\":\"" + messageId + "\",\"text\":\"" + text + "\"}";
        return call(
                post("/api/v1/conversations/" + conversationId + "/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json),
                user);
    }

    /** Full event envelopes written to the outbox for one conversation (its id is the Kafka key). */
    private List<String> outboxEvents(String conversationId) {
        return jdbc.queryForList(
                "SELECT payload FROM platform_outbox_event WHERE message_key = ?", String.class, conversationId);
    }

    private ResultActions open(UUID user, UUID peer) throws Exception {
        return call(
                post("/api/v1/conversations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"peerUserId\":\"" + peer + "\"}"),
                user);
    }

    private ResultActions call(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, UUID user)
            throws Exception {
        if (user != null) request.header(HttpHeaders.AUTHORIZATION, "Bearer " + user);
        return mvc.perform(request);
    }

    private long rows(UUID user) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM conversations WHERE participant_a_user_id = ? OR participant_b_user_id = ?",
                Long.class,
                user,
                user);
    }

    private static void allowChat(UUID a, UUID b) {
        eligiblePairs.add(pair(a.toString(), b.toString()));
    }

    private static String pair(String a, String b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    private static HttpServer startMarketplaceStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/internal/v1/chat-eligibility", exchange -> {
                forwardedAuth.add(exchange.getRequestHeaders().getFirst("Authorization"));
                var query = new java.util.HashMap<String, String>();
                for (String kv : exchange.getRequestURI().getQuery().split("&")) {
                    String[] parts = kv.split("=", 2);
                    query.put(parts[0], parts[1]);
                }
                boolean eligible = eligiblePairs.contains(pair(query.get("userA"), query.get("userB")));
                byte[] out = ("{\"eligible\":" + eligible + "}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(marketplaceDown.get() ? 500 : 200, out.length);
                exchange.getResponseBody().write(out);
                exchange.close();
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** A service-account file with a fresh key: enough for the Admin SDK to sign custom tokens offline. */
    private static String throwawayServiceAccount() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            String pem = "-----BEGIN PRIVATE KEY-----\\n"
                    + Base64.getEncoder()
                            .encodeToString(
                                    generator.generateKeyPair().getPrivate().getEncoded())
                    + "\\n-----END PRIVATE KEY-----\\n";
            Path file = Files.createTempFile("firebase-sa", ".json");
            Files.writeString(file, """
                    {"type":"service_account","project_id":"demo-tutornet","private_key_id":"test",
                     "private_key":"%s","client_email":"messaging@demo-tutornet.iam.gserviceaccount.com",
                     "client_id":"1","token_uri":"https://oauth2.googleapis.com/token"}
                    """.formatted(pem));
            file.toFile().deleteOnExit();
            return file.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
