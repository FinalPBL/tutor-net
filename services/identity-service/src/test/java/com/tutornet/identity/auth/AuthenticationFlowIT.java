package com.tutornet.identity.auth;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.application.port.in.IdentityLifecycleOperations;
import com.tutornet.identity.application.port.in.IdentityMailDelivery;
import com.tutornet.identity.application.port.out.GoogleIdentity;
import com.tutornet.identity.application.port.out.IdentityMailTransport;
import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.application.usecase.RefreshReuseException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.KeyPairGenerator;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.profiles.active=local-docs",
            "springdoc.packages-to-scan=com.tutornet.identity.adapter.in.web.auth",
            "springdoc.api-docs.enabled=true",
            "springdoc.swagger-ui.enabled=true",
            "springdoc.swagger-ui.persist-authorization=false",
            "identity.auth.enabled=true",
            "identity.integration.enabled=true",
            "identity.integration.client-id=profile-service",
            "identity.auth.issuer=http://localhost:8080",
            "identity.auth.audience=tutornet-api",
            "identity.auth.key-id=test-key",
            "identity.auth.mail-from=identity@example.test",
            "identity.auth.verification-url=http://localhost:3000/verify-email",
            "identity.auth.reset-url=http://localhost:3000/reset-password",
            "identity.auth.mail-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            "identity.auth.mail-delivery-initial-delay=1h",
            "identity.auth.rate-limit.attempts-per-minute=10000",
            "identity.auth.rate-limit.mail-attempts-per-minute=10000",
            "identity.auth.rate-limit.total-per-minute=100000",
            "platform.scheduling.enabled=false",
            "platform.messaging.outbox.enabled=true",
            "identity.provisioning.enabled=true",
            "logging.file.name=target/test-logs/auth-flow.log",
            "platform.observability.client-logging.enabled=false"
        })
@Import(AuthenticationFlowIT.MailConfiguration.class)
class AuthenticationFlowIT {
    @Autowired
    com.tutornet.identity.adapter.in.scheduling.UnverifiedAccountCleanupJob cleanup;

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final Path KEY_DIR = keys();
    private static final String PASSWORD = "A strong passphrase 2026!";
    private static final String NEW_PASSWORD = "A different passphrase 2026!";

    @Test
    void registrationRequestAcceptsOnlyEmailAndDoesNotCreateAnIdentity() throws Exception {
        String email = email();
        var response = post("register", Map.of("email", email));
        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEmpty();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM account_identifiers WHERE identifier_normalized=?", Long.class, email))
                .isZero();
    }

    @Test
    void registrationDoesNotDiscloseVerifiedEmailThroughStatusOrBody() throws Exception {
        String known = verifiedUser();
        var existing = post("register", Map.of("email", known, "password", PASSWORD));
        var unknown = post("register", Map.of("email", email(), "password", PASSWORD));
        assertThat(existing.statusCode()).isEqualTo(202);
        assertThat(unknown.statusCode()).isEqualTo(existing.statusCode());
        assertThat(existing.body()).isEqualTo(unknown.body()).isEmpty();
    }

    @Test
    void identityTimestampsFollowVerificationAndSuccessfulLogin() {
        String email = email();
        auth.register(email);
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
        var registered = auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), PASSWORD);
        assertThat(jdbc.queryForObject(
                        "SELECT updated_at=verified_at FROM account_identifiers WHERE account_id=?",
                        Boolean.class,
                        registered.accountId()))
                .isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT last_login_at IS NULL FROM accounts WHERE id=?", Boolean.class, registered.accountId()))
                .isTrue();
        var session = auth.login(email, PASSWORD);
        var loginTime = jdbc.queryForObject(
                "SELECT last_login_at FROM accounts WHERE id=?", java.sql.Timestamp.class, registered.accountId());
        assertThat(loginTime).isNotNull();
        auth.refresh(session.refreshToken());
        assertThat(jdbc.queryForObject(
                        "SELECT last_login_at FROM accounts WHERE id=?",
                        java.sql.Timestamp.class,
                        registered.accountId()))
                .isEqualTo(loginTime);
    }

    @Test
    void localSwaggerDocumentsSecurityWithoutOpeningProtectedApis() throws Exception {
        assertThat(get("/swagger-ui/index.html", null).statusCode()).isEqualTo(200);
        var response = get("/v3/api-docs", null);
        assertThat(response.statusCode()).isEqualTo(200);
        var document = json.readTree(response.body());
        assertThat(document.path("paths").has("/api/v1/client-logs/batch")).isFalse();
        assertThat(document.at("/components/securitySchemes/bearerAuth/scheme").asText())
                .isEqualTo("bearer");
        assertThat(document.at("/components/securitySchemes/serviceBasic/scheme")
                        .asText())
                .isEqualTo("basic");
        assertThat(document.at("/paths/~1api~1v1~1users~1me/get/security/0").has("bearerAuth"))
                .isTrue();
        assertThat(document.at("/paths/~1internal~1v1~1users~1{userId}~1access-context/get/security/0")
                        .has("serviceBasic"))
                .isTrue();
        assertThat(document.at("/paths/~1api~1v1~1auth~1register/post/security").size())
                .isZero();
        assertThat(get("/api/v1/users/me", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/admin/users", null).statusCode()).isEqualTo(401);
        assertThat(get("/internal/v1/users/" + UUID.randomUUID() + "/access-context", null)
                        .statusCode())
                .isEqualTo(401);
    }

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${local.server.port}")
    int port;

    @Autowired
    AuthOperations auth;

    @Autowired
    IdentityLifecycleOperations lifecycle;

    @Autowired
    CapturingMail mail;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactions;

    @Autowired
    com.tutornet.identity.application.port.out.IdentityMailQueue mailQueue;

    @Autowired
    com.tutornet.identity.application.port.in.AccountOperations accountOps;

    @Test
    void mailQueueRollsBackWithBusinessMutationAndRejectsStaleAcknowledgement() {
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        String rolledBack = email();
        long before = jdbc.queryForObject("SELECT count(*) FROM identity_mail_deliveries", Long.class);
        tx.executeWithoutResult(status -> {
            auth.register(rolledBack);
            status.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_mail_deliveries", Long.class))
                .isEqualTo(before);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM account_identifiers WHERE identifier_normalized=?",
                        Long.class,
                        rolledBack))
                .isZero();
        // Isolate this claim from other tests' retryable deliveries without deleting them.
        jdbc.update("UPDATE identity_mail_deliveries SET available_at=now()+interval '1 hour'");
        auth.register(email());
        var first = mailQueue.claim(java.time.Instant.now()).orElseThrow();
        byte[] encrypted = jdbc.queryForObject(
                "SELECT payload FROM identity_mail_deliveries WHERE id=?", byte[].class, first.id());
        assertThat(new String(encrypted, java.nio.charset.StandardCharsets.ISO_8859_1))
                .doesNotContain(first.token(), first.email());
        assertThat(mailQueue.claim(java.time.Instant.now())).isEmpty();
        jdbc.update("UPDATE identity_mail_deliveries SET lease_until=now()-interval '1 second' WHERE id=?", first.id());
        var second = mailQueue.claim(java.time.Instant.now()).orElseThrow();
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.claim()).isNotEqualTo(first.claim());
        mailQueue.complete(first);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_mail_deliveries WHERE id=?", Long.class, first.id()))
                .isEqualTo(1);
        mailQueue.complete(second);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_mail_deliveries WHERE id=?", Long.class, first.id()))
                .isZero();
        jdbc.update("UPDATE identity_mail_deliveries SET available_at=now()");
    }

    @Test
    void newRegistrationWritesCreatedEventToTransactionalOutbox() throws Exception {
        String email = email();
        var registration = completedUser(email, PASSWORD);

        var row = jdbc.queryForMap(
                "SELECT id,event_type,event_version,message_key,payload FROM platform_outbox_event WHERE message_key=?",
                registration.userId().toString());
        assertThat(row.get("event_type")).isEqualTo("identity.user.created");
        assertThat(row.get("event_version")).isEqualTo(1);
        assertThat(row.get("payload").toString()).contains("\"eventType\":\"identity.user.created\"");
        assertThat(row.get("payload").toString()).contains("\"userId\":\"" + registration.userId() + "\"");
        assertThat(row.get("id").toString())
                .isEqualTo(json.readTree(row.get("payload").toString())
                        .get("eventId")
                        .asText());
    }

    @Test
    void freshGoogleRegistrationPublishesOnceAndReturningLoginDoesNotDuplicate() {
        String email = email();
        var proof = new GoogleIdentity.Proof("google-" + UUID.randomUUID(), email, true);

        var first = lifecycle.completeGoogleLogin(proof);
        var firstUser = userId(email);
        lifecycle.completeGoogleLogin(proof);

        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=? AND event_type=?",
                        Long.class,
                        firstUser.toString(),
                        "identity.user.created"))
                .isEqualTo(1);
        String payload = jdbc.queryForObject(
                "SELECT payload FROM platform_outbox_event WHERE message_key=? AND event_type=?",
                String.class,
                firstUser.toString(),
                "identity.user.created");
        assertThat(payload).contains("\"userId\":\"" + firstUser + "\"");
        assertThat(first).isNotNull();
    }

    @Test
    void concurrentLocalRegistrationPublishesExactlyOneCreatedEvent() throws Exception {
        String email = email();
        try (var executor = Executors.newFixedThreadPool(8)) {
            var tasks = IntStream.range(0, 8)
                    .mapToObj(i -> (Callable<Boolean>) () -> {
                        auth.register(email);
                        return true;
                    })
                    .toList();
            for (var result : executor.invokeAll(tasks))
                assertThat(result.get()).isTrue();
        }
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_pending_registrations WHERE email=?", Long.class, email))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM account_identifiers WHERE identifier_normalized=?", Long.class, email))
                .isZero();
        var registered = auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), PASSWORD);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?",
                        Long.class,
                        registered.userId().toString()))
                .isEqualTo(1);
    }

    @Test
    void registrationRollbackLeavesNoUserOrCreatedEvent() {
        String email = email();
        auth.register(email);
        String completionToken = mail.token(email, "COMPLETE_REGISTRATION");
        long usersBefore = jdbc.queryForObject("SELECT count(*) FROM users", Long.class);
        long eventsBefore = jdbc.queryForObject("SELECT count(*) FROM platform_outbox_event", Long.class);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> {
            auth.completeRegistration(completionToken, PASSWORD);
            status.setRollbackOnly();
        });

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users", Long.class))
                .isEqualTo(usersBefore);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM platform_outbox_event", Long.class))
                .isEqualTo(eventsBefore);
        assertThat(auth.completeRegistration(completionToken, PASSWORD).userId())
                .isNotNull();
    }

    @Test
    void completingLegacyUnverifiedEmailDoesNotCreateAnotherCreatedEvent() {
        String email = email();
        var first = legacyUser(email, NEW_PASSWORD);
        long before = jdbc.queryForObject(
                "SELECT count(*) FROM platform_outbox_event WHERE message_key=?",
                Long.class,
                first.userId().toString());
        auth.register(email);
        var completed = auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), PASSWORD);
        assertThat(completed.userId()).isEqualTo(first.userId());
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?",
                        Long.class,
                        first.userId().toString()))
                .isEqualTo(before);
        assertThat(auth.login(email, PASSWORD).accessToken()).isNotBlank();
        assertThatThrownBy(() -> auth.login(email, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
    }

    @Test
    void cleanupPreservesConsumedRefreshTokensUntilExpiryAndReplayStillRevokesFamily() {
        String email = verifiedUser();
        var first = auth.login(email, PASSWORD);
        var second = auth.refresh(first.refreshToken());
        auth.purgeExpiredTokens();
        assertThatThrownBy(() -> auth.refresh(first.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.refresh(second.refreshToken())).isInstanceOf(AuthFailure.class);
        UUID id = userId(email);
        jdbc.update("UPDATE identity_refresh_tokens SET expires_at=now()-interval '1 second' WHERE user_id=?", id);
        jdbc.update("UPDATE identity_action_tokens SET expires_at=now()-interval '1 second' WHERE user_id=?", id);
        auth.purgeExpiredTokens();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_refresh_tokens WHERE user_id=?", Long.class, id))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_action_tokens WHERE user_id=?", Long.class, id))
                .isZero();
    }

    @Test
    void readApisDoNotWaitForUserOrAdministrationWriteLocks() throws Exception {
        String email = adminEmail();
        UUID id = userId(email);
        var token = auth.login(email, PASSWORD);
        var decoded = json.readTree(
                java.util.Base64.getUrlDecoder().decode(token.accessToken().split("\\.")[1]));
        var caller = new com.tutornet.identity.application.port.in.AccountOperations.Caller(
                id,
                UUID.fromString(decoded.get("sid").asText()),
                decoded.get("auth_version").asLong());
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactions);
        try (var executor = Executors.newSingleThreadExecutor()) {
            tx.executeWithoutResult(status -> {
                jdbc.execute("SELECT pg_advisory_xact_lock(73194001)");
                jdbc.queryForList("SELECT id FROM users WHERE id=? FOR UPDATE", id);
                var read = executor.submit(() -> {
                    assertThat(auth.me(id).userId()).isEqualTo(id);
                    assertThat(accountOps.accessContext(id).accountEnabled()).isTrue();
                    assertThat(accountOps.users(caller, email, 0, 10).items()).hasSize(1);
                    assertThat(accountOps.user(caller, id).roles()).contains("ADMIN");
                });
                try {
                    read.get(3, java.util.concurrent.TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new AssertionError("Reads waited for write locks", e);
                }
            });
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry p) {
        p.add(
                "identity.integration.secret-hash",
                () -> new com.tutornet.identity.adapter.out.security.InternalServiceSecretEncoder()
                        .encode("integration-test-only-secret-0123456789abcdefg"));
        p.add("spring.datasource.url", postgres::getJdbcUrl);
        p.add("spring.datasource.username", postgres::getUsername);
        p.add("spring.datasource.password", postgres::getPassword);
        p.add("identity.auth.private-key", () -> KEY_DIR.resolve("private.pem").toString());
        p.add("identity.auth.public-key", () -> KEY_DIR.resolve("public.pem").toString());
    }

    private static Path keys() {
        try {
            var gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            var key = gen.generateKeyPair();
            Path dir = Files.createTempDirectory("identity-test-keys");
            Files.writeString(
                    dir.resolve("private.pem"),
                    pem("PRIVATE KEY", key.getPrivate().getEncoded()));
            Files.writeString(
                    dir.resolve("public.pem"), pem("PUBLIC KEY", key.getPublic().getEncoded()));
            dir.toFile().deleteOnExit();
            dir.resolve("private.pem").toFile().deleteOnExit();
            dir.resolve("public.pem").toFile().deleteOnExit();
            return dir;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(String type, byte[] bytes) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(bytes) + "\n-----END " + type + "-----\n";
    }

    @Test
    void registerVerifyLoginRefreshLogoutAndResetOverHttp() throws Exception {
        String email = email();
        var registration = post("register", Map.of("email", email));
        assertThat(registration.statusCode()).isEqualTo(202);
        assertThat(post("login", Map.of("email", email, "password", PASSWORD)).statusCode())
                .isEqualTo(401);
        String verification = mail.token(email, "COMPLETE_REGISTRATION");
        assertThat(registration.body()).doesNotContain(verification, PASSWORD);
        var completion = post("registrations/complete", Map.of("token", verification, "password", PASSWORD));
        assertThat(completion.statusCode()).isEqualTo(200);
        String user = json.readTree(completion.body()).get("userId").asText();
        assertThat(post("registrations/complete", Map.of("token", verification, "password", PASSWORD))
                        .statusCode())
                .isEqualTo(400);
        var login = post("login", Map.of("email", email, "password", PASSWORD));
        assertThat(login.statusCode()).isEqualTo(200);
        assertThat(login.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        JsonNode first = json.readTree(login.body());
        var me = get("/api/v1/auth/me", first.get("accessToken").asText());
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(me.body()).contains(user, "LEARNER").doesNotContain("ADMIN", PASSWORD);
        var refresh =
                post("refresh", Map.of("refreshToken", first.get("refreshToken").asText()));
        assertThat(refresh.statusCode()).isEqualTo(200);
        JsonNode rotated = json.readTree(refresh.body());
        assertThat(rotated.get("refreshToken").asText())
                .isNotEqualTo(first.get("refreshToken").asText());
        assertThat(post(
                                "logout",
                                Map.of(
                                        "refreshToken",
                                        rotated.get("refreshToken").asText()))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/auth/me", rotated.get("accessToken").asText()).statusCode())
                .isEqualTo(401);
        assertThat(post(
                                "refresh",
                                Map.of(
                                        "refreshToken",
                                        rotated.get("refreshToken").asText()))
                        .statusCode())
                .isEqualTo(401);
        var beforeReset = auth.login(email, PASSWORD);
        assertThat(post("password/reset/request", Map.of("email", email)).statusCode())
                .isEqualTo(202);
        String reset = mail.token(email, "RESET_PASSWORD");
        assertThat(post("password/reset/confirm", Map.of("token", reset, "password", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(post("password/reset/confirm", Map.of("token", reset, "password", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(400);
        assertThat(post("login", Map.of("email", email, "password", PASSWORD)).statusCode())
                .isEqualTo(401);
        assertThat(post("login", Map.of("email", email, "password", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(200);
        assertThat(get("/api/v1/auth/me", beforeReset.accessToken()).statusCode())
                .isEqualTo(401);
        assertThatThrownBy(() -> auth.refresh(beforeReset.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThat(jdbc.queryForObject(
                        "SELECT auth_version FROM users WHERE id=?", Integer.class, UUID.fromString(user)))
                .isEqualTo(2);
    }

    @Test
    void replayRevocationCommitsEvenThoughRefreshThrows() throws Exception {
        String email = verifiedUser();
        var first = auth.login(email, PASSWORD);
        var next = auth.refresh(first.refreshToken());
        assertThatThrownBy(() -> auth.refresh(first.refreshToken())).isInstanceOf(RefreshReuseException.class);
        assertThatThrownBy(() -> auth.refresh(next.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThat(get("/api/v1/auth/me", next.accessToken()).statusCode()).isEqualTo(401);
    }

    @Test
    void simultaneousRefreshHasOneWinnerAndRevokesFamilyOnReuse() throws Exception {
        var session = auth.login(verifiedUser(), PASSWORD);
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch start = new CountDownLatch(1);
            Callable<Object> refresh = () -> {
                start.await();
                try {
                    return auth.refresh(session.refreshToken());
                } catch (AuthFailure e) {
                    return e;
                }
            };
            var a = executor.submit(refresh);
            var b = executor.submit(refresh);
            start.countDown();
            List<Object> results = List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
            assertThat(results.stream()
                            .filter(AuthOperations.Tokens.class::isInstance)
                            .count())
                    .isEqualTo(1);
            assertThat(results.stream()
                            .filter(RefreshReuseException.class::isInstance)
                            .count())
                    .isEqualTo(1);
            var winner = (AuthOperations.Tokens) results.stream()
                    .filter(AuthOperations.Tokens.class::isInstance)
                    .findFirst()
                    .orElseThrow();
            assertThatThrownBy(() -> auth.refresh(winner.refreshToken())).isInstanceOf(AuthFailure.class);
        }
    }

    @Test
    void tokensAreHashedPurposeBoundExpiringAndSingleUse() {
        String pending = email(), existing = verifiedUser();
        auth.register(pending);
        String registration = mail.token(pending, "COMPLETE_REGISTRATION");
        auth.requestReset(existing);
        String reset = mail.token(existing, "RESET_PASSWORD");
        assertThatThrownBy(() -> auth.completeRegistration(reset, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.reset(registration, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(jdbc.queryForList("SELECT token_hash FROM identity_pending_registrations", String.class))
                .allMatch(h -> h.matches("[a-f0-9]{64}"))
                .doesNotContain(registration);
        assertThat(jdbc.queryForList("SELECT token_hash FROM identity_action_tokens", String.class))
                .allMatch(h -> h.matches("[a-f0-9]{64}"))
                .doesNotContain(reset);
        jdbc.update(
                "UPDATE identity_pending_registrations SET expires_at=now()-interval '1 second' WHERE email=?",
                pending);
        jdbc.update(
                "UPDATE identity_action_tokens SET expires_at=now()-interval '1 second' WHERE user_id=?",
                userId(existing));
        assertThatThrownBy(() -> auth.completeRegistration(registration, PASSWORD))
                .isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.reset(reset, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
    }

    @Test
    void resetProvesEmailOwnershipButRejectsWeakPassword() {
        String email = email();
        legacyUser(email, PASSWORD);
        auth.requestReset(email);
        String reset = mail.token(email, "RESET_PASSWORD");
        assertThatThrownBy(() -> auth.reset(reset, "weak"))
                .isInstanceOf(com.tutornet.identity.domain.InvalidPasswordException.class);
        auth.reset(reset, NEW_PASSWORD);
        assertThat(auth.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.reset(reset, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
    }

    @Test
    void duplicateRegistrationIsAcceptedAndSmtpFailureKeepsPendingDeliveryWithoutCreatingUser() {
        String email = verifiedUser();
        long users = jdbc.queryForObject("SELECT count(*) FROM users", Long.class);
        auth.register(email.toUpperCase(Locale.ROOT));
        String failed = "fail-" + email();
        mail.failFor.add(failed);
        auth.register(failed);
        mail.deliver();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users", Long.class))
                .isEqualTo(users);
        assertThat(mail.messages).doesNotContainKey(failed + ":COMPLETE_REGISTRATION");
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_pending_registrations WHERE email=?", Long.class, failed))
                .isEqualTo(1);
        mail.failFor.remove(failed);
        jdbc.update("UPDATE identity_mail_deliveries SET available_at=now()");
        auth.completeRegistration(mail.token(failed, "COMPLETE_REGISTRATION"), PASSWORD);
        assertThat(auth.login(failed, PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void resendIsThrottledWithoutCancellingOwnersLinkAndCompletionConsumesAllLinks() {
        String email = email();
        auth.register(email);
        String old = mail.token(email, "COMPLETE_REGISTRATION");
        auth.requestVerification(email);
        assertThat(mail.token(email, "COMPLETE_REGISTRATION")).isEqualTo(old);
        jdbc.update(
                "UPDATE identity_pending_registrations SET created_at=now()-interval '2 minutes' WHERE email=?", email);
        auth.requestVerification(email);
        String newer = mail.replacementToken(email, "COMPLETE_REGISTRATION", old);
        assertThat(newer).isNotEqualTo(old);
        auth.completeRegistration(old, PASSWORD);
        assertThatThrownBy(() -> auth.completeRegistration(newer, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(auth.login(email, PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void unknownEmailHasSameRequestResponseAndNoTokenInBody() throws Exception {
        String known = verifiedUser();
        for (String path : List.of("verification/request", "password/reset/request")) {
            var a = post(path, Map.of("email", known));
            var b = post(path, Map.of("email", email()));
            assertThat(a.statusCode()).isEqualTo(202);
            assertThat(b.statusCode()).isEqualTo(a.statusCode());
            assertThat(b.body()).isEqualTo(a.body()).isEmpty();
        }
    }

    @Test
    void expiredAndDisabledSessionsCannotRefreshOrAccess() throws Exception {
        String email = verifiedUser();
        var session = auth.login(email, PASSWORD);
        jdbc.update(
                "UPDATE users SET status='DISABLED' WHERE id=(SELECT user_id FROM accounts a JOIN account_identifiers i ON i.account_id=a.id WHERE i.identifier_normalized=?)",
                email);
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.refresh(session.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThat(get("/api/v1/auth/me", session.accessToken()).statusCode()).isEqualTo(401);
        String other = verifiedUser();
        var expired = auth.login(other, PASSWORD);
        jdbc.update(
                "UPDATE identity_refresh_tokens SET expires_at=now()-interval '1 second' WHERE user_id=(SELECT user_id FROM accounts a JOIN account_identifiers i ON i.account_id=a.id WHERE i.identifier_normalized=?)",
                other);
        assertThatThrownBy(() -> auth.refresh(expired.refreshToken())).isInstanceOf(AuthFailure.class);
    }

    @Test
    void publicJwksNeverExposesPrivateMaterialAndUnlistedEndpointsStayDenied() throws Exception {
        var jwks = get("/.well-known/jwks.json", null);
        assertThat(jwks.statusCode()).isEqualTo(200);
        JsonNode key = json.readTree(jwks.body()).get("keys").get(0);
        assertThat(key.get("kid").asText()).isEqualTo("test-key");
        assertThat(key.has("d")).isFalse();
        assertThat(key.has("p")).isFalse();
        assertThat(key.has("q")).isFalse();
        assertThat(get("/api/v1/auth/me", null).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/auth/me", "forged.token.value").statusCode()).isEqualTo(401);
        assertThat(post("admin", Map.of()).statusCode()).isIn(401, 403);
        assertThat(post("login", Map.of("email", "@bad", "password", "secret")).statusCode())
                .isEqualTo(400);
        assertThat(post("register", Map.of("email", "invalid-email")).statusCode())
                .isEqualTo(400);
        assertThat(get("/platform_outbox_event", null).statusCode()).isEqualTo(401);
        assertThat(jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success", String.class))
                .contains("1", "10", "11", "12", "13");
        assertThat(jdbc.queryForObject("SELECT to_regclass('platform_outbox_event')", String.class))
                .isEqualTo("platform_outbox_event");
    }

    @Test
    void smtpFailureOnRequestDoesNotRevealAccountAndKeepsTokenForRetry() throws Exception {
        String email = verifiedUser();
        mail.failFor.add(email);
        var response = post("password/reset/request", Map.of("email", email));
        assertThat(response.statusCode()).isEqualTo(202);
        assertThat(response.body()).isEmpty();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_action_tokens t JOIN accounts a ON a.user_id=t.user_id JOIN account_identifiers i ON i.account_id=a.id WHERE i.identifier_normalized=? AND t.purpose='RESET_PASSWORD'",
                        Long.class,
                        email))
                .isEqualTo(1);
        mail.deliver();
        assertThat(post("password/reset/request", Map.of("email", email())).statusCode())
                .isEqualTo(202);
    }

    @Test
    void simultaneousVerificationConsumesTokenOnce() throws Exception {
        String email = email();
        auth.register(email);
        String token = mail.token(email, "COMPLETE_REGISTRATION");
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch start = new CountDownLatch(1);
            Callable<Boolean> verify = () -> {
                start.await();
                try {
                    auth.completeRegistration(token, PASSWORD);
                    return true;
                } catch (AuthFailure e) {
                    return false;
                }
            };
            var a = executor.submit(verify);
            var b = executor.submit(verify);
            start.countDown();
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void refreshPreservesAbsoluteExpiryAndStoresOnlyHashes() {
        var first = auth.login(verifiedUser(), PASSWORD);
        var before =
                jdbc.queryForObject("SELECT max(expires_at) FROM identity_refresh_tokens", java.sql.Timestamp.class);
        var next = auth.refresh(first.refreshToken());
        assertThat(jdbc.queryForObject("SELECT max(expires_at) FROM identity_refresh_tokens", java.sql.Timestamp.class))
                .isEqualTo(before);
        assertThat(jdbc.queryForList("SELECT token_hash FROM identity_refresh_tokens", String.class))
                .allMatch(h -> h.matches("[a-f0-9]{64}"))
                .doesNotContain(first.refreshToken(), next.refreshToken());
    }

    @Test
    void targetAliasesAndAccountSecurity() throws Exception {
        String email = email();
        assertThat(post("register", Map.of("email", email)).statusCode()).isEqualTo(202);
        assertThat(post("email-verifications/resend", Map.of("email", email)).statusCode())
                .isEqualTo(202);
        assertThat(post("email-verifications/confirm", Map.of("token", mail.token(email, "COMPLETE_REGISTRATION")))
                        .statusCode())
                .isEqualTo(400);
        auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), PASSWORD);
        var tokens = auth.login(email, PASSWORD);
        assertThat(get("/api/v1/users/me", tokens.accessToken()).statusCode()).isEqualTo(200);
        assertThat(post("token/refresh", Map.of("refreshToken", tokens.refreshToken()))
                        .statusCode())
                .isEqualTo(200);
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/password",
                                tokens.accessToken(),
                                Map.of("currentPassword", "wrong password", "newPassword", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(401);
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/password",
                                tokens.accessToken(),
                                Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", tokens.accessToken()).statusCode()).isEqualTo(401);
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(auth.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
        assertThat(post("password-reset-requests", Map.of("email", email)).statusCode())
                .isEqualTo(202);
        assertThat(post(
                                "password-resets/confirm",
                                Map.of("token", mail.token(email, "RESET_PASSWORD"), "password", PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(post(
                                "password-resets/confirm",
                                Map.of("token", mail.token(email, "RESET_PASSWORD"), "password", PASSWORD))
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void sessionsAreFamiliesAndOwnershipIsEnforced() throws Exception {
        String email = verifiedUser();
        var first = auth.login(email, PASSWORD);
        var second = auth.login(email, PASSWORD);
        var rotated = auth.refresh(second.refreshToken());
        JsonNode sessions = json.readTree(
                get("/api/v1/users/me/sessions", first.accessToken()).body());
        assertThat(sessions.size()).isEqualTo(2);
        String other = null;
        for (JsonNode row : sessions)
            if (!row.get("current").asBoolean()) other = row.get("sessionId").asText();
        assertThat(other).isNotNull();
        var stranger = auth.login(verifiedUser(), PASSWORD);
        assertThat(call("DELETE", "/api/v1/users/me/sessions/" + other, stranger.accessToken(), null)
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("DELETE", "/api/v1/users/me/sessions/" + other, first.accessToken(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(call("DELETE", "/api/v1/users/me/sessions/" + other, first.accessToken(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", rotated.accessToken()).statusCode()).isEqualTo(401);
        assertThat(call("DELETE", "/api/v1/users/me/sessions", first.accessToken(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", first.accessToken()).statusCode()).isEqualTo(401);
    }

    @Test
    void concurrentAdminDemotionsCannotRemoveBothAdministrators() throws Exception {
        jdbc.update("DELETE FROM user_roles WHERE role_id IN (SELECT id FROM roles WHERE code='ADMIN')");
        String first = adminEmail(), second = adminEmail();
        var one = auth.login(first, PASSWORD);
        var two = auth.login(second, PASSWORD);
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> {
                start.await();
                return call(
                                "DELETE",
                                "/api/v1/admin/users/" + userId(first) + "/roles/ADMIN",
                                one.accessToken(),
                                Map.of("reason", "concurrent self demotion"))
                        .statusCode();
            });
            var b = pool.submit(() -> {
                start.await();
                return call(
                                "DELETE",
                                "/api/v1/admin/users/" + userId(second) + "/roles/ADMIN",
                                two.accessToken(),
                                Map.of("reason", "concurrent self demotion"))
                        .statusCode();
            });
            start.countDown();
            assertThat(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 409);
        }
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE r.code='ADMIN'",
                        Long.class))
                .isEqualTo(1L);
    }

    private UUID userId(String email) {
        return jdbc.queryForObject(
                "SELECT a.user_id FROM accounts a JOIN account_identifiers i ON i.account_id=a.id WHERE i.identifier_normalized=?",
                UUID.class,
                email);
    }

    private String adminEmail() {
        String email = verifiedUser();
        jdbc.update(
                "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,CURRENT_TIMESTAMP FROM roles WHERE code='ADMIN'",
                userId(email));
        return email;
    }

    private java.util.List<String> rolesClaim(String accessToken) throws Exception {
        var payload = Base64.getUrlDecoder().decode(accessToken.split("\\.")[1]);
        var roles = new java.util.ArrayList<String>();
        json.readTree(payload).get("roles").forEach(role -> roles.add(role.asText()));
        return roles;
    }

    @Test
    void grantingTutorKeepsSessionsAndTheNextRefreshCarriesTheRoleWhileRevokingCutsEveryToken() throws Exception {
        String admin = adminEmail();
        var adminToken = auth.login(admin, PASSWORD);
        String email = verifiedUser();
        UUID id = userId(email);
        var first = auth.login(email, PASSWORD);
        var second = auth.login(email, PASSWORD);
        String path = "/api/v1/admin/users/" + id + "/roles/TUTOR";
        long versionBefore = accountOps.accessContext(id).version();
        assertThat(rolesClaim(first.accessToken())).containsExactly("LEARNER");

        assertThat(call("PUT", path, adminToken.accessToken(), Map.of("reason", "approved application"))
                        .statusCode())
                .isEqualTo(204);

        // Nobody is logged out, and the old access token still works but does not claim TUTOR yet.
        assertThat(get("/api/v1/users/me", first.accessToken()).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/users/me", second.accessToken()).statusCode()).isEqualTo(200);
        assertThat(rolesClaim(first.accessToken())).containsExactly("LEARNER");
        // Profile compares this version, so it must move even though no session was revoked.
        var context = accountOps.accessContext(id);
        assertThat(context.roles()).contains("TUTOR");
        assertThat(context.version()).isGreaterThan(versionBefore);

        // The refresh token issued before the grant still works and the new access token carries TUTOR.
        var refreshed = auth.refresh(first.refreshToken());
        assertThat(rolesClaim(refreshed.accessToken())).containsExactlyInAnyOrder("LEARNER", "TUTOR");
        assertThat(get("/api/v1/users/me", refreshed.accessToken()).statusCode())
                .isEqualTo(200);

        // Granting again is a no-op.
        long versionAfterGrant = accountOps.accessContext(id).version();
        assertThat(call("PUT", path, adminToken.accessToken(), Map.of("reason", "again"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(accountOps.accessContext(id).version()).isEqualTo(versionAfterGrant);

        // Revoking leaves no token that still says TUTOR, old or new.
        assertThat(call("DELETE", path, adminToken.accessToken(), Map.of("reason", "assignment withdrawn"))
                        .statusCode())
                .isEqualTo(204);
        for (String stale : java.util.List.of(first.accessToken(), second.accessToken(), refreshed.accessToken()))
            assertThat(get("/api/v1/users/me", stale).statusCode()).isEqualTo(401);
        assertThatThrownBy(() -> auth.refresh(refreshed.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.refresh(second.refreshToken())).isInstanceOf(AuthFailure.class);
        assertThat(accountOps.accessContext(id).version()).isGreaterThan(versionAfterGrant);
        // A fresh login works and no longer carries the role.
        assertThat(rolesClaim(auth.login(email, PASSWORD).accessToken())).containsExactly("LEARNER");
    }

    @Test
    void adminAndRoleOperationsRevokeOldTokensAndAuditChanges() throws Exception {
        String admin = adminEmail();
        var token = auth.login(admin, PASSWORD);
        String email = verifiedUser();
        UUID id = userId(email);
        var user = auth.login(email, PASSWORD);
        String path = "/api/v1/admin/users/" + id;
        assertThat(get("/api/v1/admin/users", user.accessToken()).statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/admin/users?size=101", token.accessToken()).statusCode())
                .isEqualTo(400);
        assertThat(get("/api/v1/admin/users", token.accessToken()).statusCode()).isEqualTo(200);
        String details = get(path, token.accessToken()).body();
        assertThat(details).contains(email).doesNotContain("passwordHash", "token_hash");
        assertThat(get("/api/v1/admin/roles", token.accessToken()).statusCode()).isEqualTo(200);
        assertThat(call("PUT", path + "/roles/TUTOR", token.accessToken(), Map.of("reason", "approved application"))
                        .statusCode())
                .isEqualTo(204);
        // Gaining a role keeps the session; only losing one revokes it (see the dedicated test below).
        assertThat(get("/api/v1/users/me", user.accessToken()).statusCode()).isEqualTo(200);
        assertThat(get(path + "/roles", token.accessToken()).body()).contains("TUTOR");
        assertThat(call("DELETE", path + "/roles/TUTOR", token.accessToken(), Map.of("reason", "assignment withdrawn"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", user.accessToken()).statusCode()).isEqualTo(401);
        assertThat(call("PUT", path + "/roles/ROOT", token.accessToken(), Map.of("reason", "invalid"))
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("POST", path + "/lock", token.accessToken(), Map.of("reason", "security incident"))
                        .statusCode())
                .isEqualTo(204);
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(call("POST", path + "/unlock", token.accessToken(), Map.of("reason", "resolved incident"))
                        .statusCode())
                .isEqualTo(204);
        var newSession = auth.login(email, PASSWORD);
        assertThat(call("DELETE", path + "/sessions", token.accessToken(), Map.of("reason", "support request"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", newSession.accessToken()).statusCode())
                .isEqualTo(401);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM identity_security_audit WHERE target_user_id=?", Long.class, id))
                .isEqualTo(5L);
    }

    @Test
    void finalAdminCannotBeLockedOrDemoted() throws Exception {
        // Isolate this invariant from admins created by other test methods.
        jdbc.update("DELETE FROM user_roles WHERE role_id IN (SELECT id FROM roles WHERE code='ADMIN')");
        String email = adminEmail();
        UUID id = userId(email);
        var token = auth.login(email, PASSWORD);
        String path = "/api/v1/admin/users/" + id;
        assertThat(call("POST", path + "/lock", token.accessToken(), Map.of("reason", "test last admin"))
                        .statusCode())
                .isEqualTo(409);
        assertThat(call("DELETE", path + "/roles/ADMIN", token.accessToken(), Map.of("reason", "test last admin"))
                        .statusCode())
                .isEqualTo(409);
        assertThat(get("/api/v1/admin/roles", token.accessToken()).statusCode()).isEqualTo(200);
    }

    @Test
    void internalAccessContextRequiresSeparateServiceCredential() throws Exception {
        String email = verifiedUser();
        UUID id = userId(email);
        var token = auth.login(email, PASSWORD);
        String path = "/internal/v1/users/" + id + "/access-context";
        assertThat(get(path, null).statusCode()).isEqualTo(401);
        assertThat(get(path, token.accessToken()).statusCode()).isEqualTo(401);
        var response = internal(path, "integration-test-only-secret-0123456789abcdefg");
        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode body = json.readTree(response.body());
        assertThat(body.get("userId").asText()).isEqualTo(id.toString());
        assertThat(body.get("accountEnabled").asBoolean()).isTrue();
        assertThat(body.get("version").asLong()).isGreaterThan(0);
        assertThat(internal(path, "wrong").statusCode()).isEqualTo(401);
        assertThat(internal(
                                "/internal/v1/users/" + UUID.randomUUID() + "/access-context",
                                "integration-test-only-secret-0123456789abcdefg")
                        .statusCode())
                .isEqualTo(404);
        assertThat(get("/actuator/health", null).statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> internal(String path, String secret) throws Exception {
        String basic = Base64.getEncoder()
                .encodeToString(("profile-service:" + secret).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Authorization", "Basic " + basic)
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> call(String method, String path, String token, Map<String, String> body)
            throws Exception {
        var r = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json");
        r.method(
                method,
                body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return client.send(r.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void usernameAndEmailChangesRequireProofAndInvalidateOldSessions() throws Exception {
        String email = verifiedUser(),
                next = email(),
                name =
                        "learner_"
                                + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        var login = auth.login(email, PASSWORD);
        assertThat(get("/api/v1/usernames/" + name + "/availability", null).body())
                .contains("\"available\":true");
        assertThat(get("/api/v1/usernames/admin/availability", null).statusCode())
                .isEqualTo(400);
        assertThat(call(
                                "PUT",
                                "/api/v1/users/me/username",
                                login.accessToken(),
                                Map.of("username", name, "currentPassword", "wrong"))
                        .statusCode())
                .isEqualTo(401);
        assertThat(call(
                                "PUT",
                                "/api/v1/users/me/username",
                                login.accessToken(),
                                Map.of("username", name, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", login.accessToken()).statusCode()).isEqualTo(401);
        assertThat(get("/api/v1/usernames/" + name + "/availability", null).body())
                .contains("\"available\":false");
        var renamed = auth.login(name.toUpperCase(Locale.ROOT), PASSWORD);
        String other = verifiedUser();
        assertThat(call(
                                "PUT",
                                "/api/v1/users/me/username",
                                auth.login(other, PASSWORD).accessToken(),
                                Map.of("username", name, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(409);
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/email-change-requests",
                                renamed.accessToken(),
                                Map.of("email", next, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(202);
        String token = mail.token(next, "CHANGE_EMAIL");
        assertThat(call("POST", "/api/v1/users/me/email-change-requests/resend", renamed.accessToken(), null)
                        .statusCode())
                .isEqualTo(202);
        assertThat(mail.token(next, "CHANGE_EMAIL")).isEqualTo(token);
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/email-changes/confirm",
                                auth.login(other, PASSWORD).accessToken(),
                                Map.of("token", token))
                        .statusCode())
                .isEqualTo(400);
        assertThat(call("POST", "/api/v1/users/me/email-changes/confirm", renamed.accessToken(), Map.of("token", token))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", renamed.accessToken()).statusCode()).isEqualTo(401);
        assertThat(post("login", Map.of("email", email, "password", PASSWORD)).statusCode())
                .isEqualTo(401);
        var updated = auth.login(next, PASSWORD);
        assertThat(call("POST", "/api/v1/users/me/email-changes/confirm", updated.accessToken(), Map.of("token", token))
                        .statusCode())
                .isEqualTo(400);
    }

    @Test
    void additionalSessionApisEnforceOwnershipAndKeepCurrentFamily() throws Exception {
        String email = verifiedUser(), admin = adminEmail();
        var first = auth.login(email, PASSWORD);
        var second = auth.login(email, PASSWORD);
        var sessions = json.readTree(
                get("/api/v1/users/me/sessions", first.accessToken()).body());
        String current = null, other = null;
        for (var s : sessions) {
            if (s.get("current").asBoolean()) current = s.get("sessionId").asText();
            else other = s.get("sessionId").asText();
        }
        assertThat(get("/api/v1/users/me/sessions/" + current, first.accessToken())
                        .statusCode())
                .isEqualTo(200);
        assertThat(get(
                                "/api/v1/users/me/sessions/" + current,
                                auth.login(verifiedUser(), PASSWORD).accessToken())
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("DELETE", "/api/v1/users/me/sessions/others", first.accessToken(), null)
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", first.accessToken()).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/users/me", second.accessToken()).statusCode()).isEqualTo(401);
        String adminToken = auth.login(admin, PASSWORD).accessToken(),
                path = "/api/v1/admin/users/" + userId(email) + "/sessions";
        assertThat(get(path, adminToken).statusCode()).isEqualTo(200);
        assertThat(call("DELETE", path + "/" + UUID.randomUUID(), adminToken, Map.of("reason", "support"))
                        .statusCode())
                .isEqualTo(404);
        assertThat(call("DELETE", path + "/" + current, adminToken, Map.of("reason", "support"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", first.accessToken()).statusCode()).isEqualTo(401);
    }

    @Test
    void disableAndEnableDoNotRestoreOldSessions() throws Exception {
        String email = verifiedUser(), admin = adminEmail();
        String token = auth.login(email, PASSWORD).accessToken(),
                adminToken = auth.login(admin, PASSWORD).accessToken();
        String path = "/api/v1/admin/users/" + userId(email);
        assertThat(call("POST", "/api/v1/users/me/disable", token, Map.of("currentPassword", "wrong"))
                        .statusCode())
                .isEqualTo(401);
        assertThat(call("POST", "/api/v1/users/me/disable", token, Map.of("currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(post("login", Map.of("email", email, "password", PASSWORD)).statusCode())
                .isEqualTo(401);
        assertThat(call("POST", path + "/enable", adminToken, Map.of("reason", "restore"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", token).statusCode()).isEqualTo(401);
        var restored = auth.login(email, PASSWORD);
        assertThat(call("POST", path + "/disable", adminToken, Map.of("reason", "disable"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", restored.accessToken()).statusCode()).isEqualTo(401);
        assertThat(call("POST", path + "/unlock", adminToken, Map.of("reason", "wrong transition"))
                        .statusCode())
                .isEqualTo(409);
    }

    @Test
    void permissionChangesTakeEffectWithoutInvalidatingSessions() throws Exception {
        String admin = adminEmail(), user = verifiedUser();
        jdbc.update(
                "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,CURRENT_TIMESTAMP FROM roles WHERE code='TUTOR'",
                userId(user));
        String at = auth.login(admin, PASSWORD).accessToken(),
                ut = auth.login(user, PASSWORD).accessToken();
        assertThat(get("/api/v1/admin/roles/TUTOR", at).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/permissions", at).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/roles/TUTOR/permissions", at).statusCode())
                .isEqualTo(200);
        assertThat(get("/api/v1/admin/users", ut).statusCode()).isEqualTo(403);
        String path = "/api/v1/admin/roles/TUTOR/permissions/identity.users.read";
        assertThat(call("PUT", path, ut, Map.of("reason", "escalate")).statusCode())
                .isEqualTo(403);
        assertThat(call("PUT", path, at, Map.of("reason", "delegate read")).statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/auth/me", ut).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/users", ut).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/permissions", ut).statusCode()).isEqualTo(403);
        assertThat(call("DELETE", path, at, Map.of("reason", "remove delegation"))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/admin/users", ut).statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/auth/me", ut).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/users", auth.login(user, PASSWORD).accessToken())
                        .statusCode())
                .isEqualTo(403);
        assertThat(call(
                                "DELETE",
                                "/api/v1/admin/roles/ADMIN/permissions/identity.users.read",
                                at,
                                Map.of("reason", "cannot disable recovery"))
                        .statusCode())
                .isEqualTo(409);
    }

    @Test
    void googleSignedTokensCreateAndLinkWithoutMergingByEmail() throws Exception {
        String subject = UUID.randomUUID().toString(),
                gmail = subject + "@gmail.com",
                signed = GoogleTokenFixture.token(subject, gmail);
        var login = post("google", Map.of("idToken", signed));
        assertThat(login.statusCode()).isEqualTo(200);
        String token = json.readTree(login.body()).get("accessToken").asText();
        assertThat(get("/api/v1/users/me", token).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/users/me/auth-accounts", token).body())
                .contains("GOOGLE")
                .doesNotContain("providerSubject", "passwordHash");
        assertThat(call("DELETE", "/api/v1/users/me/auth-accounts/google", token, Map.of("currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(409);
        assertThat(post("login", Map.of("email", gmail, "password", PASSWORD)).statusCode())
                .isEqualTo(401);
        String local = verifiedUser(),
                localSubject = UUID.randomUUID().toString(),
                proof = GoogleTokenFixture.token(localSubject, local);
        assertThat(post("google", Map.of("idToken", proof)).statusCode()).isEqualTo(409);
        String lt = auth.login(local, PASSWORD).accessToken();
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/auth-accounts/google",
                                lt,
                                Map.of("idToken", proof, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(get("/api/v1/users/me", lt).statusCode()).isEqualTo(401);
        var linked = post("google", Map.of("idToken", proof));
        assertThat(linked.statusCode()).isEqualTo(200);
        String linkedToken = json.readTree(linked.body()).get("accessToken").asText();
        assertThat(get("/api/v1/users/me", linkedToken).body())
                .contains(userId(local).toString());
        assertThat(call(
                                "DELETE",
                                "/api/v1/users/me/auth-accounts/google",
                                linkedToken,
                                Map.of("currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(204);
        assertThat(post("google", Map.of("idToken", proof)).statusCode()).isEqualTo(409);
        assertThat(post("google", Map.of("idToken", "forged.token.value")).statusCode())
                .isEqualTo(401);
    }

    @Test
    void emailChangeExpiryReplacementAndSmtpRetry() throws Exception {
        String email = verifiedUser(), next = email(), failed = email();
        String token = auth.login(email, PASSWORD).accessToken();
        mail.failFor.add(failed);
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/email-change-requests",
                                token,
                                Map.of("email", failed, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(202);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_email_changes WHERE user_id=?", Long.class, userId(email)))
                .isEqualTo(1);
        mail.deliver();
        assertThat(mail.messages).doesNotContainKey(failed + ":CHANGE_EMAIL");
        jdbc.update(
                "UPDATE identity_email_changes SET created_at=now()-interval '2 minutes' WHERE user_id=?",
                userId(email));
        assertThat(call(
                                "POST",
                                "/api/v1/users/me/email-change-requests",
                                token,
                                Map.of("email", next, "currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(202);
        String old = mail.token(next, "CHANGE_EMAIL");
        jdbc.update(
                "UPDATE identity_email_changes SET created_at=created_at-INTERVAL '61 seconds' WHERE user_id=?",
                userId(email));
        assertThat(call("POST", "/api/v1/users/me/email-change-requests/resend", token, null)
                        .statusCode())
                .isEqualTo(202);
        String fresh = mail.replacementToken(next, "CHANGE_EMAIL", old);
        assertThat(fresh).isNotEqualTo(old);
        assertThat(call("POST", "/api/v1/users/me/email-changes/confirm", token, Map.of("token", old))
                        .statusCode())
                .isEqualTo(400);
        jdbc.update(
                "UPDATE identity_email_changes SET expires_at=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE user_id=?",
                userId(email));
        assertThat(call("POST", "/api/v1/users/me/email-changes/confirm", token, Map.of("token", fresh))
                        .statusCode())
                .isEqualTo(400);
        assertThat(auth.login(email, PASSWORD)).isNotNull();
    }

    @Test
    void concurrentUsernameClaimsHaveOneWinner() throws Exception {
        String a = verifiedUser(),
                b = verifiedUser(),
                name = "name_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String at = auth.login(a, PASSWORD).accessToken(),
                bt = auth.login(b, PASSWORD).accessToken();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var results = new ArrayList<Future<Integer>>();
            for (String token : List.of(at, bt))
                results.add(executor.submit(() -> {
                    start.await();
                    return call(
                                    "PUT",
                                    "/api/v1/users/me/username",
                                    token,
                                    Map.of("username", name, "currentPassword", PASSWORD))
                            .statusCode();
                }));
            start.countDown();
            assertThat(List.of(
                            results.get(0).get(20, TimeUnit.SECONDS),
                            results.get(1).get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(204, 409);
        }
    }

    @Test
    void lastAdminCannotBeDisabledBySelfOrAdmin() throws Exception {
        jdbc.update("DELETE FROM user_roles WHERE role_id=(SELECT id FROM roles WHERE code='ADMIN')");
        String email = adminEmail(), token = auth.login(email, PASSWORD).accessToken();
        assertThat(call("POST", "/api/v1/users/me/disable", token, Map.of("currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(409);
        assertThat(call(
                                "POST",
                                "/api/v1/admin/users/" + userId(email) + "/disable",
                                token,
                                Map.of("reason", "last admin"))
                        .statusCode())
                .isEqualTo(409);
        assertThat(get("/api/v1/admin/users", token).statusCode()).isEqualTo(200);
    }

    @Test
    void neitherRegistrationOrderCanSelectTheMailboxOwnersPassword() throws Exception {
        for (boolean attackerFirst : List.of(true, false)) {
            String email = email();
            String attacker = "Squatter passphrase 2026!";
            // Old clients may still send password: registration never stores or activates it.
            post("register", Map.of("email", email, "password", attackerFirst ? attacker : PASSWORD));
            jdbc.update(
                    "UPDATE identity_pending_registrations SET created_at=now()-interval '2 minutes' WHERE email=?",
                    email);
            post("register", Map.of("email", email, "password", attackerFirst ? PASSWORD : attacker));
            String token = mail.token(email, "COMPLETE_REGISTRATION");
            assertThat(post("verification/confirm", Map.of("token", token)).statusCode())
                    .isEqualTo(400);
            assertThat(post("registrations/complete", Map.of("token", token)).statusCode())
                    .isEqualTo(400);
            assertThatThrownBy(() -> auth.login(email, attacker)).isInstanceOf(AuthFailure.class);
            auth.completeRegistration(token, NEW_PASSWORD);
            assertThatThrownBy(() -> auth.login(email, attacker)).isInstanceOf(AuthFailure.class);
            assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
            assertThat(auth.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
        }
    }

    @Test
    void repeatedRegistrationKeepsResetLinkUsable() {
        String email = email();
        legacyUser(email, PASSWORD);
        auth.requestReset(email);
        String reset = mail.token(email, "RESET_PASSWORD");
        // Registration requests only queue mail: they must not consume the owner's reset link.
        auth.register(email);
        jdbc.update(
                "UPDATE identity_pending_registrations SET created_at=now()-interval '2 minutes' WHERE email=?", email);
        auth.register(email);

        auth.reset(reset, NEW_PASSWORD);
        assertThat(auth.login(email, NEW_PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void wrongCurrentPasswordIsThrottledPerAccount() throws Exception {
        String email = verifiedUser();
        String token = auth.login(email, PASSWORD).accessToken();
        Map<String, String> wrong = Map.of("currentPassword", "wrong passphrase 2026!!", "newPassword", NEW_PASSWORD);
        for (int i = 0; i < 5; i++)
            assertThat(call("POST", "/api/v1/users/me/password", token, wrong).statusCode())
                    .isEqualTo(401);
        var blocked = call(
                "POST",
                "/api/v1/users/me/password",
                token,
                Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD));
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();
        assertThat(blocked.body()).contains("AUTH_RATE_LIMITED");
    }

    @Test
    void undecodableMailDoesNotBlockTheQueue() {
        UUID poison = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO identity_mail_deliveries(id,payload,expires_at,available_at,created_at)"
                        + " VALUES (?,?,now() + interval '1 hour',now() - interval '1 hour',now())",
                poison,
                new byte[40]);
        String email = email();
        auth.register(email);

        assertThat(mail.token(email, "COMPLETE_REGISTRATION")).isNotBlank();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM identity_mail_deliveries WHERE id=?", Long.class, poison))
                .isZero();
    }

    @Test
    void cleanupIgnoresLiveLinksOnceAccountExceedsMaximumAge() {
        String email = email();
        var squatted = legacyUser(email, PASSWORD);
        jdbc.update("UPDATE users SET created_at=created_at - interval '8 days' WHERE id=?", squatted.userId());
        auth.requestReset(email);

        assertThat(cleanup.purge()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id=?", Long.class, squatted.userId()))
                .isZero();
    }

    @Test
    void cleanupDeletesUnverifiedAccountsOnlyAfterVerificationExpires() {
        String abandoned = email(), pending = email(), verified = verifiedUser();
        var gone = legacyUser(abandoned, PASSWORD);
        var kept = legacyUser(pending, PASSWORD);
        String old = "UPDATE users SET created_at=created_at - interval '2 days' WHERE id IN (?,?,?)";
        jdbc.update(old, gone.userId(), kept.userId(), userId(verified));
        jdbc.update(
                "UPDATE identity_action_tokens SET expires_at=now() - interval '1 second' WHERE user_id=?",
                gone.userId());

        assertThat(cleanup.purge()).isGreaterThanOrEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id=?", Long.class, gone.userId()))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM users WHERE id IN (?,?)", Long.class, kept.userId(), userId(verified)))
                .isEqualTo(2);
        var again = completedUser(abandoned, NEW_PASSWORD);
        assertThat(again.userId()).isNotEqualTo(gone.userId());
        assertThat(auth.login(abandoned, NEW_PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void delegatedOperatorsCannotActOnAdministrators() throws Exception {
        String admin = adminEmail(), operator = verifiedUser(), learner = verifiedUser();
        jdbc.update(
                "INSERT INTO user_roles(user_id,role_id,granted_at) SELECT ?,id,CURRENT_TIMESTAMP FROM roles WHERE code='TUTOR'",
                userId(operator));
        String grant =
                "INSERT INTO role_permissions(role_id,permission_id,granted_at) SELECT r.id,p.id,CURRENT_TIMESTAMP FROM roles r, permissions p WHERE r.code='TUTOR' AND p.code IN ('identity.users.status','identity.sessions.revoke')";
        jdbc.update(grant);
        try {
            String ot = auth.login(operator, PASSWORD).accessToken();
            var reason = Map.of("reason", "operator action");
            String adminPath = "/api/v1/admin/users/" + userId(admin);
            assertThat(call("POST", adminPath + "/lock", ot, reason).statusCode())
                    .isEqualTo(403);
            assertThat(call("POST", adminPath + "/disable", ot, reason).statusCode())
                    .isEqualTo(403);
            assertThat(call("DELETE", adminPath + "/sessions", ot, reason).statusCode())
                    .isEqualTo(403);
            assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id=?", String.class, userId(admin)))
                    .isEqualTo("ACTIVE");
            assertThat(call("POST", "/api/v1/admin/users/" + userId(learner) + "/lock", ot, reason)
                            .statusCode())
                    .isEqualTo(204);
        } finally {
            jdbc.update(
                    "DELETE FROM role_permissions WHERE role_id=(SELECT id FROM roles WHERE code='TUTOR') AND permission_id IN (SELECT id FROM permissions WHERE code IN ('identity.users.status','identity.sessions.revoke'))");
        }
    }

    @Test
    void wrongCurrentPasswordGuessesAreCappedPerAccount() throws Exception {
        String email = verifiedUser(), other = verifiedUser();
        String token = auth.login(email, PASSWORD).accessToken(),
                otherToken = auth.login(other, PASSWORD).accessToken();
        String path = "/api/v1/users/me/password";
        // A leaked access token must not turn the password-proof endpoints into an unlimited oracle.
        for (int i = 0; i < 5; i++)
            assertThat(call(
                                    "POST",
                                    path,
                                    token,
                                    Map.of("currentPassword", "wrong-guess-" + i, "newPassword", NEW_PASSWORD))
                            .statusCode())
                    .isEqualTo(401);
        var blocked = call("POST", path, token, Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD));
        assertThat(blocked.statusCode()).isEqualTo(429);
        assertThat(blocked.headers().firstValue("Retry-After")).isPresent();
        assertThat(blocked.body()).contains("AUTH_RATE_LIMITED");
        // The cap is per account across every endpoint that asks for the current password.
        assertThat(call("POST", "/api/v1/users/me/disable", token, Map.of("currentPassword", PASSWORD))
                        .statusCode())
                .isEqualTo(429);
        // Nothing changed: the old password still works, and other accounts are not affected.
        assertThat(post("login", Map.of("email", email, "password", PASSWORD)).statusCode())
                .isEqualTo(200);
        assertThat(call("POST", path, otherToken, Map.of("currentPassword", PASSWORD, "newPassword", NEW_PASSWORD))
                        .statusCode())
                .isEqualTo(204);
    }

    @Test
    void legacyVerificationLinksCannotActivateAnAttackerPassword() {
        String email = email();
        var legacy = legacyUser(email, NEW_PASSWORD);
        assertThatThrownBy(() -> auth.verify(legacyTokens.get(email))).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.completeRegistration(legacyTokens.get(email), PASSWORD))
                .isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> auth.login(email, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
        auth.register(email);
        assertThatThrownBy(() -> auth.login(email, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
        var result = auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), PASSWORD);
        assertThat(result.userId()).isEqualTo(legacy.userId());
        assertThatThrownBy(() -> auth.login(email, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(auth.login(email, PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void registrationRequestCannotOverwriteLegacyPasswordInEitherOrder() {
        for (String initial : List.of(PASSWORD, NEW_PASSWORD)) {
            String email = email();
            var legacy = legacyUser(email, initial);
            String hash = jdbc.queryForObject(
                    "SELECT password_hash FROM password_credentials WHERE account_id=?",
                    String.class,
                    legacy.accountId());
            auth.register(email);
            auth.requestVerification(email);
            assertThat(jdbc.queryForObject(
                            "SELECT password_hash FROM password_credentials WHERE account_id=?",
                            String.class,
                            legacy.accountId()))
                    .isEqualTo(hash);
            assertThatThrownBy(() -> auth.verify(legacyTokens.get(email))).isInstanceOf(AuthFailure.class);
            auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), "Mailbox owner new passphrase!");
            assertThatThrownBy(() -> auth.login(email, initial)).isInstanceOf(AuthFailure.class);
            assertThat(auth.login(email, "Mailbox owner new passphrase!").accessToken())
                    .isNotBlank();
        }
    }

    @Test
    void existingEmailHasSharedCooldownAndReceivesNoRegistrationToken() {
        String email = verifiedUser();
        jdbc.update(
                "UPDATE identity_pending_registrations SET created_at=now()-interval '2 minutes' WHERE email=?", email);
        auth.register(email.toUpperCase(Locale.ROOT));
        assertThat(mail.token(email, "ACCOUNT_EXISTS")).isEmpty();
        long before = jdbc.queryForObject(
                "SELECT count(*) FROM identity_pending_registrations WHERE email=?", Long.class, email);
        auth.requestVerification(email);
        auth.register(email);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_pending_registrations WHERE email=?", Long.class, email))
                .isEqualTo(before);
        assertThat(auth.login(email, PASSWORD).accessToken()).isNotBlank();
    }

    @Test
    void pendingRegistrationDoesNotReserveEmailAgainstGoogle() {
        String email = email();
        auth.register(email);
        String token = mail.token(email, "COMPLETE_REGISTRATION");
        lifecycle.completeGoogleLogin(new GoogleIdentity.Proof("google-" + UUID.randomUUID(), email, true));
        assertThatThrownBy(() -> auth.completeRegistration(token, PASSWORD)).isInstanceOf(AuthFailure.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM accounts WHERE user_id=?", Long.class, userId(email)))
                .isEqualTo(1);
        assertThatThrownBy(() -> auth.login(email, PASSWORD)).isInstanceOf(AuthFailure.class);
    }

    @Test
    void concurrentGoogleAndLocalCompletionNeverMergeOrCreateTwoOwners() throws Exception {
        String email = email();
        auth.register(email);
        String token = mail.token(email, "COMPLETE_REGISTRATION");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Callable<Boolean> local = () -> {
                start.await();
                try {
                    auth.completeRegistration(token, PASSWORD);
                    return true;
                } catch (AuthFailure e) {
                    return false;
                }
            };
            Callable<Boolean> google = () -> {
                start.await();
                try {
                    lifecycle.completeGoogleLogin(new GoogleIdentity.Proof("google-" + UUID.randomUUID(), email, true));
                    return true;
                } catch (com.tutornet.identity.application.usecase.AccountFailure e) {
                    return false;
                }
            };
            var a = executor.submit(local);
            var b = executor.submit(google);
            start.countDown();
            assertThat(List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM account_identifiers WHERE identifier_normalized=?", Long.class, email))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM platform_outbox_event WHERE message_key=?",
                        Long.class,
                        userId(email).toString()))
                .isEqualTo(1);
    }

    @Test
    void differentValidRegistrationTokensSerializeWithoutDeadlock() throws Exception {
        String email = email();
        auth.register(email);
        String first = mail.token(email, "COMPLETE_REGISTRATION");
        jdbc.update(
                "UPDATE identity_pending_registrations SET created_at=now()-interval '2 minutes' WHERE email=?", email);
        auth.register(email);
        String second = mail.token(email, "COMPLETE_REGISTRATION");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var futures = List.of(first, second).stream()
                    .map(token -> executor.submit((Callable<Boolean>) () -> {
                        start.await();
                        try {
                            auth.completeRegistration(token, PASSWORD);
                            return true;
                        } catch (AuthFailure e) {
                            return false;
                        }
                    }))
                    .toList();
            start.countDown();
            assertThat(List.of(
                            futures.get(0).get(20, TimeUnit.SECONDS),
                            futures.get(1).get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void expiredPendingRegistrationsArePurgedWithoutCreatingUsers() {
        String email = email();
        auth.register(email);
        jdbc.update(
                "UPDATE identity_pending_registrations SET expires_at=now()-interval '1 second' WHERE email=?", email);
        auth.purgeExpiredTokens();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM identity_pending_registrations WHERE email=?", Long.class, email))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM account_identifiers WHERE identifier_normalized=?", Long.class, email))
                .isZero();
    }

    private AuthOperations.Registration completedUser(String email, String password) {
        auth.register(email);
        return auth.completeRegistration(mail.token(email, "COMPLETE_REGISTRATION"), password);
    }

    @Test
    void weakPasswordDoesNotConsumeRegistrationProof() {
        String email = email();
        auth.register(email);
        String token = mail.token(email, "COMPLETE_REGISTRATION");
        assertThatThrownBy(() -> auth.completeRegistration(token, "weak"))
                .isInstanceOf(com.tutornet.identity.domain.InvalidPasswordException.class);
        assertThat(auth.completeRegistration(token, PASSWORD).userId()).isNotNull();
        assertThatThrownBy(() -> auth.completeRegistration(token, NEW_PASSWORD)).isInstanceOf(AuthFailure.class);
    }

    @Test
    void pendingGoogleAndDisabledAccountsHaveIdenticalRegistrationResponses() throws Exception {
        String pending = email(), google = email(), disabled = verifiedUser(), unknown = email();
        auth.register(pending);
        lifecycle.completeGoogleLogin(new GoogleIdentity.Proof("google-" + UUID.randomUUID(), google, true));
        jdbc.update("UPDATE users SET status='DISABLED' WHERE id=?", userId(disabled));
        var expected = post("register", Map.of("email", unknown));
        for (String email : List.of(pending, google, disabled)) {
            var response = post("register", Map.of("email", email));
            assertThat(response.statusCode()).isEqualTo(202).isEqualTo(expected.statusCode());
            assertThat(response.body()).isEqualTo(expected.body()).isEmpty();
            assertThat(response.headers().firstValue("Cache-Control"))
                    .isEqualTo(expected.headers().firstValue("Cache-Control"));
            assertThat(response.headers().firstValue("Location")).isEmpty();
        }
    }

    @Autowired
    com.tutornet.identity.application.port.out.IdentityStore identityStore;

    @Autowired
    com.tutornet.identity.application.port.out.PasswordHasher passwordHasher;

    @Autowired
    com.tutornet.identity.application.port.out.AuthTokens authTokens;

    @Autowired
    com.tutornet.identity.application.port.out.IdentityProvisioningEventPublisher provisioningEvents;

    private final Map<String, String> legacyTokens = new HashMap<>();

    private AuthOperations.Registration legacyUser(String email, String password) {
        legacyTokens.put(email, authTokens.opaque());
        return new org.springframework.transaction.support.TransactionTemplate(transactions).execute(status -> {
            var now = java.time.Instant.now();
            var account = identityStore
                    .register(email, passwordHasher.encode(password), now)
                    .account();
            identityStore.addAction(
                    new com.tutornet.identity.domain.ActionToken(
                            authTokens.hash(legacyTokens.get(email)),
                            account.userId(),
                            "VERIFY_EMAIL",
                            account.authVersion(),
                            now.plusSeconds(86400),
                            false),
                    now);
            provisioningEvents.publish(account.userId(), null);
            return new AuthOperations.Registration(account.userId(), account.accountId());
        });
    }

    private String verifiedUser() {
        String email = email();
        completedUser(email, PASSWORD);
        return email;
    }

    private String email() {
        return "test-" + UUID.randomUUID() + "@example.test";
    }

    private HttpResponse<String> post(String path, Map<String, String> body) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/" + path))
                        .timeout(Duration.ofSeconds(20))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(20));
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class MailConfiguration {
        @Bean
        @org.springframework.context.annotation.Primary
        com.tutornet.identity.application.port.out.GoogleIdentity testGoogleIdentity() {
            var verifier = GoogleTokenFixture.verifier();
            return raw -> {
                assertThat(org.springframework.transaction.support.TransactionSynchronizationManager
                                .isActualTransactionActive())
                        .isFalse();
                return verifier.verify(raw);
            };
        }

        @Bean
        @org.springframework.context.annotation.Primary
        CapturingMail capturingMail() {
            return new CapturingMail();
        }
    }

    static class CapturingMail implements IdentityMailTransport {
        private final Map<String, String> messages = new ConcurrentHashMap<>();
        private final Map<String, List<String>> delivered = new ConcurrentHashMap<>();
        final Set<String> failFor = ConcurrentHashMap.newKeySet();

        @Override
        public void send(String email, String purpose, String token) {
            assertThat(
                            org.springframework.transaction.support.TransactionSynchronizationManager
                                    .isActualTransactionActive())
                    .isFalse();
            if (failFor.contains(email)) throw new AuthFailure(AuthFailure.Code.MAIL_UNAVAILABLE);
            String key = email + ":" + purpose;
            delivered
                    .computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>())
                    .add(token);
            messages.put(key, token);
        }

        @org.springframework.beans.factory.annotation.Autowired
        org.springframework.beans.factory.ObjectProvider<IdentityMailDelivery> delivery;

        void deliver() {
            delivery.getObject().deliverBatch();
        }

        String token(String email, String purpose) {
            String key = email + ":" + purpose;
            for (int attempt = 0; attempt < 10 && !messages.containsKey(key); attempt++) deliver();
            return Objects.requireNonNull(messages.get(key));
        }

        String replacementToken(String email, String purpose, String previous) {
            String key = email + ":" + purpose;
            List<String> history = delivered.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>());
            int before = history.size();
            for (int attempt = 0; attempt < 10; attempt++) {
                deliver();
                for (int i = before; i < history.size(); i++) {
                    String current = history.get(i);
                    if (!current.equals(previous)) return current;
                }
            }
            return Objects.requireNonNull(messages.get(key));
        }
    }
}
