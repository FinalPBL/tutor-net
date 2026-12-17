package com.tutornet.marketplace.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.marketplace.MarketplaceTestQuota;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.platform.web.error.InfrastructureException;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.net.ssl.KeyManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Marketplace HTTP -> real mTLS Skill Spring process -> isolated Skill PostgreSQL. */
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(OrderAnnotation.class)
@Import(MarketplaceTestQuota.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "platform.security.mode=JWT",
            "platform.security.jwt-issuer-uri=http://127.0.0.1:1",
            "platform.security.jwt-jwk-set-uri=http://127.0.0.1:1/jwks",
            "platform.security.jwt-audience=tutornet-api",
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=true",
            "tutornet.grpc.skill.enabled=true",
            "tutornet.grpc.skill.authority=localhost",
            "tutornet.grpc.skill.deadline=2s",
            "tutornet.grpc.skill.max-retries=0"
        })
class MarketplaceSkillSpringE2EIT {
    @Autowired
    private MarketplaceTestQuota quota;

    // Independent Spring JVMs can take longer to boot than the Docker containers on a cold host.
    private static final Duration PROCESS_STARTUP_TIMEOUT = Duration.ofMinutes(2);
    private static final String PASSWORD = "changeit";
    private static final String ALLOWED = "spiffe://tutornet/marketplace-service";
    private static final Path SKILL_JAR =
            resolveSkillJar(System.getProperty("c03.skill.jar"), Path.of(System.getProperty("user.dir")));

    @Container
    static final PostgreSQLContainer<?> marketplaceDb = new PostgreSQLContainer<>("postgres:18-alpine");

    static final PostgreSQLContainer<?> negativeMarketplaceDb = new PostgreSQLContainer<>("postgres:18-alpine");

    static final PostgreSQLContainer<?> skillDb = new PostgreSQLContainer<>("postgres:18-alpine");
    private static final Path tlsDirectory;
    private static final Material tls;
    private static final int skillPort;
    private static Process skillProcess;
    private static final KeyPair externalJwtKeys = generateJwtKeys();
    private static UUID activeSubject = UUID.randomUUID();
    private static UUID activeGrade = UUID.randomUUID();
    private static UUID inactiveSubject = UUID.randomUUID();
    private static UUID inactiveGrade = UUID.randomUUID();
    private static final UUID learnerUser = UUID.randomUUID();
    private static final UUID tutorUser = UUID.randomUUID();
    private static UUID opportunity;

    static {
        try {
            tlsDirectory = Files.createTempDirectory("marketplace-skill-e2e-");
            tls = Material.create(tlsDirectory);
            skillPort = reservePort();
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        marketplaceDb.start();
        skillDb.start();
        registry.add("spring.datasource.url", marketplaceDb::getJdbcUrl);
        registry.add("spring.datasource.username", marketplaceDb::getUsername);
        registry.add("spring.datasource.password", marketplaceDb::getPassword);
        registry.add("tutornet.grpc.skill.target", () -> "127.0.0.1:" + skillPort);
        registry.add("tutornet.grpc.skill.certificate-chain", () -> tls.marketplaceCertificate.toString());
        registry.add("tutornet.grpc.skill.private-key", () -> tls.marketplaceKey.toString());
        registry.add("tutornet.grpc.skill.trust-certificate-collection", () -> tls.caCertificate.toString());
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @LocalServerPort
    private int httpPort;

    @Autowired
    private JdbcTemplate marketplaceJdbc;

    private RestClient http;

    @BeforeAll
    static void startSkill() throws Exception {
        if (!skillDb.isRunning()) skillDb.start();
        if (!Files.isRegularFile(SKILL_JAR))
            throw new IllegalStateException("C02 Skill provider JAR is missing: " + SKILL_JAR
                    + ". Set -Dc03.skill.jar=<path-to-skill-service-0.1.0-SNAPSHOT.jar> "
                    + "or build services/skill-service first.");
        skillProcess = new ProcessBuilder(
                        javaExecutable(),
                        "-jar",
                        SKILL_JAR.toString(),
                        "--server.port=0",
                        "--spring.datasource.url=" + skillDb.getJdbcUrl(),
                        "--spring.datasource.username=" + skillDb.getUsername(),
                        "--spring.datasource.password=" + skillDb.getPassword(),
                        "--platform.messaging.kafka.enabled=false",
                        "--platform.messaging.outbox.enabled=false",
                        "--platform.messaging.inbox.enabled=false",
                        "--tutornet.grpc.server.enabled=true",
                        "--tutornet.grpc.server.port=" + skillPort,
                        "--tutornet.grpc.server.certificate-chain=" + tls.serverCertificate,
                        "--tutornet.grpc.server.private-key=" + tls.serverKey,
                        "--tutornet.grpc.server.trust-certificate-collection=" + tls.caCertificate,
                        "--tutornet.grpc.server.allowed-client-identity=" + ALLOWED)
                .redirectErrorStream(true)
                .start();
        Thread.startVirtualThread(() -> drain(skillProcess));
        awaitPort(skillPort);
        seedSkill();
    }

    @BeforeEach
    void setUp() {
        http = RestClient.builder().baseUrl("http://127.0.0.1:" + httpPort).build();
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> {
            String subject = call.getArgument(0);
            String role = subject.equals("tutor") ? "TUTOR" : "LEARNER";
            String userId = subject.equals("tutor") ? tutorUser.toString() : learnerUser.toString();
            return Jwt.withTokenValue(subject)
                    .header("alg", "none")
                    .subject(subject.equals("learner") || subject.equals("tutor") ? userId : subject)
                    .claim("roles", List.of(role))
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(600))
                    .build();
        });
    }

    @AfterAll
    static void stopSkill() throws Exception {
        stopSkillProcess();
        skillDb.stop();
        if (tlsDirectory != null)
            try (Stream<Path> paths = Files.walk(tlsDirectory)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            }
    }

    // A listening TCP port does not guarantee the mTLS channel and seeded Skill database are ready.
    // Probe the real read-only RPC before issuing the single HTTP write, keeping its deadline intact.
    private void awaitSkillReady(ActiveSubjectGradeValidationPort skill) throws InterruptedException {
        Instant end = Instant.now().plusSeconds(15);
        while (true) {
            try {
                skill.validate(activeSubject, activeGrade);
                return;
            } catch (InfrastructureException failure) {
                Status.Code code = Status.fromThrowable(failure).getCode();
                if ((code != Status.Code.UNAVAILABLE && code != Status.Code.DEADLINE_EXCEEDED)
                        || !Instant.now().isBefore(end)) {
                    throw failure;
                }
                Thread.sleep(250);
            }
        }
    }

    @Test
    @Order(1)
    void activeSubjectAndGradeValidateThroughRealSkillAndPersistOpportunity(
            @Autowired ActiveSubjectGradeValidationPort skill) throws InterruptedException {
        awaitSkillReady(skill);
        Counts before = counts();
        ResponseEntity<String> response = create(activeSubject, activeGrade);
        assertThat(response.getStatusCode().value())
                .as("Create opportunity response: %s", response.getBody())
                .isEqualTo(201);
        opportunity = UUID.fromString(response.getBody().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));
        assertThat(quota.consumedFor(learnerUser, "MARKETPLACE_REQUEST", opportunity))
                .isTrue();
        Counts after = counts();
        assertThat(after.opportunities).isEqualTo(before.opportunities + 1);
        assertThat(after.outbox).isEqualTo(before.outbox);
        assertThat(outboxTypes()).doesNotContain("marketplace.opportunity.created");
        assertThat(marketplaceJdbc.queryForObject(
                        "SELECT count(*) FROM tutoring_opportunities WHERE id = ?", Integer.class, opportunity))
                .isEqualTo(1);
    }

    @Test
    @Order(2)
    void inactiveSubjectIsRejectedBeforePersistence() {
        assertRejectedWithoutMutation(inactiveSubject, activeGrade, 422);
    }

    @Test
    @Order(3)
    void inactiveGradeIsRejectedBeforePersistence() {
        assertRejectedWithoutMutation(activeSubject, inactiveGrade, 422);
    }

    @Test
    @Order(4)
    void unknownSubjectIsRejectedBeforePersistence() {
        assertRejectedWithoutMutation(UUID.randomUUID(), activeGrade, 422);
    }

    @Test
    @Order(5)
    void unknownGradeIsRejectedBeforePersistence() {
        assertRejectedWithoutMutation(activeSubject, UUID.randomUUID(), 422);
    }

    @Test
    @Order(6)
    void wrongUriSanIsRejectedByRealSkillTls() throws Exception {
        assertGrpcFailure(tls.unauthorizedClient, Status.Code.PERMISSION_DENIED);
    }

    @Test
    @Order(7)
    void missingClientCertificateCannotHandshakeWithRealSkill() throws Exception {
        assertGrpcFailure(tls.caCertificate, Status.Code.UNAVAILABLE);
    }

    @Test
    @Order(8)
    void untrustedClientCertificateCannotHandshakeWithRealSkill() throws Exception {
        assertGrpcFailure(tls.untrustedClient, Status.Code.UNAVAILABLE);
    }

    @Test
    @Order(9)
    void wrongUriSanFailsClosedThroughIndependentMarketplaceHttpProcess() throws Exception {
        assertHttpTlsNegative(tls.unauthorizedClient, Status.Code.PERMISSION_DENIED);
    }

    @Test
    @Order(10)
    void untrustedCaFailsClosedThroughIndependentMarketplaceHttpProcess() throws Exception {
        assertHttpTlsNegative(tls.untrustedClient, Status.Code.UNAVAILABLE);
    }

    @Test
    @Order(11)
    void deadlineIsEnforcedByRealSkillChannel() throws Exception {
        ManagedChannel channel = tls.channel(tls.marketplaceKeyStore, 1);
        try {
            var stub = SkillValidationServiceGrpc.newBlockingStub(channel).withDeadlineAfter(1, TimeUnit.NANOSECONDS);
            assertThatThrownBy(() -> stub.validateActiveSubjectGrade(request()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(ex -> ((StatusRuntimeException) ex).getStatus().getCode())
                    .isEqualTo(Status.Code.DEADLINE_EXCEEDED);
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    @Order(12)
    void httpDeadlineExceededFailsClosedWithoutMarketplaceMutation() throws Exception {
        Counts before = counts();
        try (var connection =
                DriverManager.getConnection(skillDb.getJdbcUrl(), skillDb.getUsername(), skillDb.getPassword())) {
            connection.setAutoCommit(false);
            try (var statement = connection.createStatement()) {
                statement.execute("LOCK TABLE subjects IN ACCESS EXCLUSIVE MODE");
            }

            ResponseEntity<String> response = create(activeSubject, activeGrade);
            assertThat(response.getStatusCode().value()).isEqualTo(503);
            assertThat(counts()).isEqualTo(before);
            connection.rollback();
        }
    }

    @Test
    @Order(13)
    void unauthorizedUpdateIsRejectedBeforeRemoteValidation() {
        Counts before = counts();
        ResponseEntity<String> response = http.put()
                .uri("/api/v1/opportunities/" + opportunity)
                .header(HttpHeaders.AUTHORIZATION, "Bearer tutor")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload(activeSubject, activeGrade))
                .exchange((request, result) -> new ResponseEntity<>(result.getStatusCode()));
        assertThat(response.getStatusCode().value()).isEqualTo(403);
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @Order(14)
    void invalidSkillReferenceOnUpdatePreservesOpportunityAndOutbox() {
        Counts before = counts();
        Map<String, Object> original = opportunityRow();
        ResponseEntity<String> response = http.put()
                .uri("/api/v1/opportunities/" + opportunity)
                .header(HttpHeaders.AUTHORIZATION, "Bearer learner")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload(UUID.randomUUID(), activeGrade))
                .exchange((request, result) -> new ResponseEntity<>(result.getStatusCode()));
        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(counts()).isEqualTo(before);
        assertThat(opportunityRow()).isEqualTo(original);
    }

    @Test
    @Order(15)
    void invalidUpdateDoesNotMutateOpportunityOrOutbox() {
        Counts before = counts();
        ResponseEntity<String> response = http.put()
                .uri("/api/v1/opportunities/" + opportunity)
                .header(HttpHeaders.AUTHORIZATION, "Bearer learner")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .exchange((request, result) -> new ResponseEntity<>(result.getStatusCode()));
        assertThat(response.getStatusCode().value()).isIn(400, 422);
        assertThat(counts()).isEqualTo(before);
    }

    @Test
    @Order(16)
    void skillOutageFailsClosedWithoutMarketplaceMutation() throws Exception {
        stopSkillProcess();
        assertThat(skillProcess.isAlive()).isFalse();
        Counts before = counts();
        ResponseEntity<String> response = create(activeSubject, activeGrade);
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(counts()).isEqualTo(before);
    }

    private static void stopSkillProcess() throws InterruptedException {
        if (skillProcess == null || !skillProcess.isAlive()) return;
        skillProcess.destroy();
        if (skillProcess.waitFor(25, TimeUnit.SECONDS)) return;
        skillProcess.destroyForcibly();
        if (!skillProcess.waitFor(25, TimeUnit.SECONDS))
            throw new IllegalStateException("Skill provider process did not terminate after forced shutdown");
    }

    private ResponseEntity<String> create(UUID subject, UUID grade) {
        return http.post()
                .uri("/api/v1/opportunities")
                .header(HttpHeaders.AUTHORIZATION, "Bearer learner")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload(subject, grade))
                .exchange((request, result) -> new ResponseEntity<>(
                        new String(result.getBody().readAllBytes()), result.getHeaders(), result.getStatusCode()));
    }

    private void assertRejectedWithoutMutation(UUID subject, UUID grade, int status) {
        Counts before = counts();
        assertThat(create(subject, grade).getStatusCode().value()).isEqualTo(status);
        assertThat(counts()).isEqualTo(before);
    }

    private Counts counts() {
        return new Counts(
                marketplaceJdbc.queryForObject("SELECT count(*) FROM tutoring_opportunities", Integer.class),
                marketplaceJdbc.queryForObject("SELECT count(*) FROM platform_outbox_event", Integer.class));
    }

    private List<String> outboxTypes() {
        return marketplaceJdbc.queryForList("SELECT event_type FROM platform_outbox_event", String.class);
    }

    private Map<String, Object> opportunityRow() {
        return marketplaceJdbc.queryForMap(
                "SELECT subject_id, grade_id, title, description, teaching_mode, online_platform, fee_amount, fee_unit, status FROM tutoring_opportunities WHERE id = ?",
                opportunity);
    }

    private static String payload(UUID subject, UUID grade) {
        return "{\"subjectId\":\"%s\",\"gradeId\":\"%s\",\"title\":\"Maths\",\"description\":\"Help\",\"teachingMode\":\"ONLINE\",\"onlinePlatform\":\"Meet\",\"feeAmount\":150000,\"feeUnit\":\"SESSION\",\"timePreferences\":[{\"dayOfWeek\":\"MONDAY\",\"startTime\":\"18:00\",\"endTime\":\"20:00\"}]}"
                .formatted(subject, grade);
    }

    private static ValidateActiveSubjectGradeRequest request() {
        return ValidateActiveSubjectGradeRequest.newBuilder()
                .setSubjectId(activeSubject.toString())
                .setGradeId(activeGrade.toString())
                .build();
    }

    private static void assertGrpcFailure(Path client, Status.Code status) throws Exception {
        ManagedChannel channel = tls.channel(client, 2_000);
        try {
            assertThatThrownBy(() ->
                            SkillValidationServiceGrpc.newBlockingStub(channel).validateActiveSubjectGrade(request()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(ex -> ((StatusRuntimeException) ex).getStatus().getCode())
                    .isEqualTo(status);
        } finally {
            channel.shutdownNow();
        }
    }

    private void assertHttpTlsNegative(Path clientStore, Status.Code grpcStatus) throws Exception {
        negativeMarketplaceDb.start();
        int port = reservePort();
        HttpServer jwks = startJwksServer();
        Path log = Path.of("target", "c03-tls-negative-logs", clientStore.getFileName() + ".log")
                .toAbsolutePath();
        Files.createDirectories(log.getParent());
        Process marketplace = new ProcessBuilder(
                        javaExecutable(),
                        "-jar",
                        Path.of("target", "marketplace-service-0.1.0-SNAPSHOT.jar")
                                .toAbsolutePath()
                                .toString(),
                        "--spring.profiles.active=local",
                        "--server.port=" + port,
                        "--platform.security.mode=JWT",
                        "--platform.security.jwt-issuer-uri=http://127.0.0.1:"
                                + jwks.getAddress().getPort() + "/issuer",
                        "--platform.security.jwt-jwk-set-uri=http://127.0.0.1:"
                                + jwks.getAddress().getPort() + "/jwks",
                        "--platform.security.jwt-audience=tutornet-api",
                        "--spring.datasource.url=" + negativeMarketplaceDb.getJdbcUrl(),
                        "--spring.datasource.username=" + negativeMarketplaceDb.getUsername(),
                        "--spring.datasource.password=" + negativeMarketplaceDb.getPassword(),
                        "--platform.messaging.kafka.enabled=false",
                        "--platform.messaging.outbox.enabled=true",
                        "--tutornet.grpc.skill.enabled=true",
                        "--tutornet.grpc.skill.target=127.0.0.1:" + skillPort,
                        "--tutornet.grpc.skill.authority=localhost",
                        "--tutornet.grpc.skill.certificate-chain=" + clientCertificate(clientStore),
                        "--tutornet.grpc.skill.private-key=" + clientKey(clientStore),
                        "--tutornet.grpc.skill.trust-certificate-collection=" + tls.caCertificate,
                        "--tutornet.grpc.skill.max-retries=0")
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        try {
            awaitHttp(marketplace, port, log);
            Counts before = counts(negativeMarketplaceDb);
            ResponseEntity<String> response = RestClient.builder()
                    .baseUrl("http://127.0.0.1:" + port)
                    .build()
                    .post()
                    .uri("/api/v1/opportunities")
                    .header(
                            HttpHeaders.AUTHORIZATION,
                            "Bearer "
                                    + externalJwt("http://127.0.0.1:"
                                            + jwks.getAddress().getPort() + "/issuer"))
                    .header("X-Request-Id", "c03-tls-negative")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload(activeSubject, activeGrade))
                    .exchange((request, result) -> new ResponseEntity<>(
                            new String(result.getBody().readAllBytes()), result.getHeaders(), result.getStatusCode()));
            assertThat(response.getStatusCode().value()).isEqualTo(503);
            assertThat(counts(negativeMarketplaceDb)).isEqualTo(before);
            assertThat(outboxTypes(negativeMarketplaceDb)).isEmpty();
            assertGrpcFailure(clientStore, grpcStatus);
        } finally {
            marketplace.destroy();
            if (!marketplace.waitFor(10, TimeUnit.SECONDS)) marketplace.destroyForcibly();
            jwks.stop(0);
            negativeMarketplaceDb.stop();
        }
    }

    private static HttpServer startJwksServer() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        Map<String, Object> jwks = new JWKSet(new RSAKey.Builder((RSAPublicKey) externalJwtKeys.getPublic())
                        .keyID("c03-test-key")
                        .build())
                .toJSONObject();
        String jwksJson = new ObjectMapper().writeValueAsString(jwks);
        server.createContext("/jwks", exchange -> {
            byte[] body = jwksJson.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        return server;
    }

    private static KeyPair generateJwtKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static String externalJwt(String issuer) {
        Instant now = Instant.now();
        RSAKey key = new RSAKey.Builder((RSAPublicKey) externalJwtKeys.getPublic())
                .privateKey((RSAPrivateKey) externalJwtKeys.getPrivate())
                .keyID("c03-test-key")
                .build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of("tutornet-api"))
                .subject(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("roles", List.of("LEARNER"))
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type("at+jwt").build(), claims))
                .getTokenValue();
    }

    private Counts counts(PostgreSQLContainer<?> database) throws Exception {
        try (var connection = DriverManager.getConnection(
                        database.getJdbcUrl(), database.getUsername(), database.getPassword());
                var opportunities = connection.createStatement();
                var outbox = connection.createStatement()) {
            try (var a = opportunities.executeQuery("SELECT count(*) FROM tutoring_opportunities")) {
                a.next();
                try (var b = outbox.executeQuery("SELECT count(*) FROM platform_outbox_event")) {
                    b.next();
                    return new Counts(a.getInt(1), b.getInt(1));
                }
            }
        }
    }

    private List<String> outboxTypes(PostgreSQLContainer<?> database) throws Exception {
        try (var connection = DriverManager.getConnection(
                        database.getJdbcUrl(), database.getUsername(), database.getPassword());
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT event_type FROM platform_outbox_event")) {
            List<String> result = new ArrayList<>();
            while (rows.next()) result.add(rows.getString(1));
            return result;
        }
    }

    private static Path clientCertificate(Path store) {
        return store.equals(tls.unauthorizedClient)
                ? tlsDirectory.resolve("unauthorized.pem")
                : tlsDirectory.resolve("untrusted.pem");
    }

    private static Path clientKey(Path store) {
        return store.equals(tls.unauthorizedClient)
                ? tlsDirectory.resolve("unauthorized-key.pem")
                : tlsDirectory.resolve("untrusted-key.pem");
    }

    private static void awaitHttp(Process process, int port, Path log) throws Exception {
        Instant end = Instant.now().plus(PROCESS_STARTUP_TIMEOUT);
        while (Instant.now().isBefore(end)) {
            if (!process.isAlive()) {
                throw new IllegalStateException("Marketplace exited with code " + process.exitValue() + ". See " + log);
            }
            try {
                ResponseEntity<String> response = RestClient.builder()
                        .baseUrl("http://127.0.0.1:" + port)
                        .build()
                        .get()
                        .uri("/actuator/health")
                        .exchange((request, result) -> new ResponseEntity<>(result.getStatusCode()));
                if (response.getStatusCode().is2xxSuccessful()
                        || response.getStatusCode().is4xxClientError()) return;
            } catch (RuntimeException ignored) {
            }
            Thread.sleep(250);
        }
        throw new IllegalStateException(
                "Marketplace HTTP process did not become ready on port " + port + ". See " + log);
    }

    private static void seedSkill() throws Exception {
        try (var c = DriverManager.getConnection(skillDb.getJdbcUrl(), skillDb.getUsername(), skillDb.getPassword())) {
            insert(c, activeSubject, "ACTIVE", "Active subject");
            insert(c, inactiveSubject, "INACTIVE", "Inactive subject");
            try (var s = c.prepareStatement("INSERT INTO grades(id,code,name,status) VALUES (?, ?, ?, ?)")) {
                for (UUID id : List.of(activeGrade, inactiveGrade)) {
                    s.setObject(1, id);
                    s.setString(2, "GRADE-" + id);
                    s.setString(3, "Grade");
                    s.setString(4, id.equals(activeGrade) ? "ACTIVE" : "INACTIVE");
                    s.executeUpdate();
                }
            }
        }
    }

    private static void insert(java.sql.Connection c, UUID id, String status, String name) throws Exception {
        try (var s = c.prepareStatement("INSERT INTO subjects(id,code,name,status) VALUES (?, ?, ?, ?)")) {
            s.setObject(1, id);
            s.setString(2, "SUBJECT-" + id);
            s.setString(3, name);
            s.setString(4, status);
            s.executeUpdate();
        }
    }

    private record Counts(int opportunities, int outbox) {}

    private static void awaitPort(int port) throws Exception {
        Instant end = Instant.now().plus(PROCESS_STARTUP_TIMEOUT);
        while (Instant.now().isBefore(end)) {
            if (!skillProcess.isAlive()) {
                throw new IllegalStateException("Skill exited with code " + skillProcess.exitValue());
            }
            try (var socket = new java.net.Socket("127.0.0.1", port)) {
                return;
            } catch (IOException ignored) {
                Thread.sleep(250);
            }
        }
        throw new IllegalStateException("Skill gRPC process did not open port " + port);
    }

    private static void drain(Process p) {
        try (var in = p.getInputStream()) {
            in.transferTo(System.out);
        } catch (IOException ignored) {
        }
    }

    private static String javaExecutable() {
        String executable = System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", executable).toString();
    }

    static Path resolveSkillJar(String configured, Path marketplaceModule) {
        Path jar = configured == null || configured.isBlank()
                ? marketplaceModule
                        .resolve("../skill-service/target/skill-service-0.1.0-SNAPSHOT.jar")
                        .normalize()
                : Path.of(configured).toAbsolutePath().normalize();
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("C02 Skill provider JAR is missing: " + jar
                    + ". Set -Dc03.skill.jar=<path-to-skill-service-0.1.0-SNAPSHOT.jar> "
                    + "or build services/skill-service first.");
        }
        return jar;
    }

    private static int reservePort() throws IOException {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private record Material(
            Path caCertificate,
            Path serverCertificate,
            Path serverKey,
            Path marketplaceCertificate,
            Path marketplaceKey,
            Path marketplaceKeyStore,
            Path untrustedClient,
            Path unauthorizedClient,
            Path directory) {
        static Material create(Path dir) throws Exception {
            Path ca = dir.resolve("ca.p12"), caCert = dir.resolve("ca.crt");
            keytool(
                    "-genkeypair",
                    "-alias",
                    "ca",
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-dname",
                    "CN=C03 CA",
                    "-ext",
                    "bc=ca:true",
                    "-keystore",
                    ca,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            exportCertificate(ca, "ca", caCert);
            Path serverStore = leaf(dir, ca, caCert, "server", "CN=localhost", "SAN=dns:localhost", "serverAuth");
            Path clientStore =
                    leaf(dir, ca, caCert, "marketplace", "CN=Marketplace", "SAN=uri:" + ALLOWED, "clientAuth");
            Path wrongCa = dir.resolve("wrong-ca.p12"), wrongCaCert = dir.resolve("wrong-ca.crt");
            keytool(
                    "-genkeypair",
                    "-alias",
                    "wrong-ca",
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-dname",
                    "CN=Wrong CA",
                    "-ext",
                    "bc=ca:true",
                    "-keystore",
                    wrongCa,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            exportCertificate(wrongCa, "wrong-ca", wrongCaCert);
            Path untrusted =
                    leaf(dir, wrongCa, wrongCaCert, "untrusted", "CN=Untrusted", "SAN=uri:" + ALLOWED, "clientAuth");
            Path unauthorized = leaf(
                    dir,
                    ca,
                    caCert,
                    "unauthorized",
                    "CN=Other",
                    "SAN=uri:spiffe://tutornet/other-service",
                    "clientAuth");
            Path serverPem = dir.resolve("server.pem"),
                    serverKey = dir.resolve("server-key.pem"),
                    clientPem = dir.resolve("marketplace.pem"),
                    clientKey = dir.resolve("marketplace-key.pem");
            writePem(serverStore, "server", serverPem, serverKey);
            writePem(clientStore, "marketplace", clientPem, clientKey);
            writePem(
                    unauthorized, "unauthorized", dir.resolve("unauthorized.pem"), dir.resolve("unauthorized-key.pem"));
            writePem(untrusted, "untrusted", dir.resolve("untrusted.pem"), dir.resolve("untrusted-key.pem"));
            return new Material(
                    caCert, serverPem, serverKey, clientPem, clientKey, clientStore, untrusted, unauthorized, dir);
        }

        ManagedChannel channel(Path store, long deadlineMs) throws Exception {
            var builder = GrpcSslContexts.forClient().trustManager(caCertificate.toFile());
            if (!store.equals(caCertificate)) builder.keyManager(keyManagers(store));
            var ssl = builder.build();
            return NettyChannelBuilder.forAddress("127.0.0.1", skillPort)
                    .overrideAuthority("localhost")
                    .sslContext(ssl)
                    .build();
        }

        private static Path leaf(Path dir, Path ca, Path caCert, String alias, String dn, String san, String eku)
                throws Exception {
            Path store = dir.resolve(alias + ".p12"),
                    csr = dir.resolve(alias + ".csr"),
                    signed = dir.resolve(alias + ".crt");
            keytool(
                    "-genkeypair",
                    "-alias",
                    alias,
                    "-keyalg",
                    "RSA",
                    "-keysize",
                    "2048",
                    "-validity",
                    "2",
                    "-dname",
                    dn,
                    "-ext",
                    san,
                    "-keystore",
                    store,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            keytool("-certreq", "-alias", alias, "-keystore", store, "-storepass", PASSWORD, "-file", csr);
            keytool(
                    "-gencert",
                    "-alias",
                    ca.getFileName().toString().startsWith("wrong") ? "wrong-ca" : "ca",
                    "-keystore",
                    ca,
                    "-storepass",
                    PASSWORD,
                    "-infile",
                    csr,
                    "-outfile",
                    signed,
                    "-rfc",
                    "-validity",
                    "2",
                    "-ext",
                    san,
                    "-ext",
                    "EKU=" + eku);
            keytool(
                    "-importcert",
                    "-alias",
                    "ca",
                    "-keystore",
                    store,
                    "-storepass",
                    PASSWORD,
                    "-noprompt",
                    "-file",
                    caCert);
            keytool(
                    "-importcert",
                    "-alias",
                    alias,
                    "-keystore",
                    store,
                    "-storepass",
                    PASSWORD,
                    "-noprompt",
                    "-file",
                    signed);
            return store;
        }

        private static void exportCertificate(Path store, String alias, Path target) throws Exception {
            keytool(
                    "-exportcert",
                    "-alias",
                    alias,
                    "-keystore",
                    store,
                    "-storepass",
                    PASSWORD,
                    "-rfc",
                    "-file",
                    target);
        }

        private static KeyManagerFactory keyManagers(Path storePath) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(storePath)) {
                store.load(in, PASSWORD.toCharArray());
            }
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store, PASSWORD.toCharArray());
            return factory;
        }

        private static KeyStore readStore(Path storePath) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(storePath)) {
                store.load(in, PASSWORD.toCharArray());
            }
            return store;
        }

        private static void writePem(Path storePath, String alias, Path cert, Path key) throws Exception {
            KeyStore store = readStore(storePath);
            X509Certificate certificate = (X509Certificate) store.getCertificate(alias);
            PrivateKey privateKey = (PrivateKey) store.getKey(alias, PASSWORD.toCharArray());
            Files.writeString(cert, pem("CERTIFICATE", certificate.getEncoded()));
            Files.writeString(key, pem("PRIVATE KEY", privateKey.getEncoded()));
        }

        private static String pem(String type, byte[] bytes) {
            return "-----BEGIN " + type + "-----\n"
                    + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(bytes) + "\n-----END " + type
                    + "-----\n";
        }

        private static void keytool(Object... args) throws Exception {
            List<String> command = new ArrayList<>();
            command.add(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
            for (Object arg : args) command.add(String.valueOf(arg));
            Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(p.getInputStream().readAllBytes());
            if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0)
                throw new IllegalStateException("keytool failed: " + output);
        }
    }
}
