package com.tutornet.profile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.profile.adapter.out.storage.S3MockObjectStorageTestConfiguration;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Profile HTTP -> production IdentityClient -> actual C04 Spring gRPC listener. */
@Testcontainers(disabledWithoutDocker = true)
@org.springframework.context.annotation.Import(S3MockObjectStorageTestConfiguration.class)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.profiles.active=test",
            "platform.security.mode=JWT",
            "platform.messaging.kafka.enabled=true",
            "identity.transport=grpc",
            "spring.kafka.properties.security.protocol=PLAINTEXT",
            "identity.base-url=http://127.0.0.1:1",
            "identity.issuer=http://127.0.0.1:1",
            "identity.jwks-uri=http://127.0.0.1:1/jwks",
            "identity.client-id=profile-service",
            "identity.client-secret=test-secret",
            "identity.grpc.authority=localhost",
            "identity.grpc.deadline=10s"
        })
class ProfileIdentitySpringE2EIT {
    private static final String PASSWORD = "changeit";
    private static final String ALLOWED = "spiffe://tutornet/profile-service";
    private static final Path IDENTITY_JAR =
            resolveIdentityJar(System.getProperty("c05.identity.jar"), Path.of(System.getProperty("user.dir")));

    static Path resolveIdentityJar(String configured, Path profileModule) {
        Path jar = configured == null || configured.isBlank()
                ? profileModule
                        .resolve("../identity-service/target/identity-service-0.1.0-SNAPSHOT.jar")
                        .normalize()
                : Path.of(configured).toAbsolutePath().normalize();
        if (!Files.isRegularFile(jar)) {
            throw new IllegalStateException("C04 Identity JAR is unavailable at "
                    + jar
                    + ". Set -Dc05.identity.jar=<path-to-identity-service-0.1.0-SNAPSHOT.jar> "
                    + "or build services/identity-service first.");
        }
        return jar;
    }

    @Container
    static final PostgreSQLContainer<?> profileDb = new PostgreSQLContainer<>("postgres:18-alpine");

    @Container
    static final org.testcontainers.kafka.KafkaContainer kafka =
            new org.testcontainers.kafka.KafkaContainer("apache/kafka:4.1.0");

    @Container
    static final org.testcontainers.containers.GenericContainer<?> s3mock =
            new org.testcontainers.containers.GenericContainer<>("adobe/s3mock:latest")
                    .withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "profile-v2")
                    .withExposedPorts(9090);

    @Container
    static final org.testcontainers.containers.GenericContainer<?> mailSink =
            new org.testcontainers.containers.GenericContainer<>("axllent/mailpit:latest").withExposedPorts(1025);

    static final PostgreSQLContainer<?> identityDb = new PostgreSQLContainer<>("postgres:18-alpine");

    private static final Path tlsDirectory;
    private static final Material tls;
    private static final int identityPort;
    private static final Path identityLog;
    private static Process identityProcess;
    private static UUID enabledUser = UUID.randomUUID();
    private static UUID disabledUser = UUID.randomUUID();
    private static UUID multiRoleUser = UUID.randomUUID();
    private static boolean profilesSeeded;

    static {
        try {
            tlsDirectory = Files.createTempDirectory("profile-identity-e2e-");
            tls = Material.create(tlsDirectory);
            identityPort = tls.reservePort();
            Path logDirectory = Path.of("target", "c05-runtime-logs").toAbsolutePath();
            Files.createDirectories(logDirectory);
            identityLog = logDirectory.resolve("identity-" + Instant.now().toEpochMilli() + ".log");
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        profileDb.start();
        identityDb.start();
        registry.add("spring.datasource.url", profileDb::getJdbcUrl);
        registry.add("spring.datasource.username", profileDb::getUsername);
        registry.add("spring.datasource.password", profileDb::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("test.s3.endpoint", () -> "http://" + s3mock.getHost() + ":" + s3mock.getMappedPort(9090));
        registry.add("profile.storage.bucket", () -> "profile-v2");
        registry.add("identity.grpc.target", () -> "127.0.0.1:" + identityPort);
        registry.add("identity.grpc.trust-certificate-collection", () -> tls.caCertificate.toString());
        registry.add("identity.grpc.client-certificate-chain", () -> tls.profileCertificate.toString());
        registry.add("identity.grpc.client-private-key", () -> tls.profileKey.toString());
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @LocalServerPort
    private int httpPort;

    @Autowired
    private JdbcTemplate profileJdbc;

    private RestClient http;

    @BeforeAll
    static void startIdentity() throws Exception {
        if (!identityDb.isRunning()) identityDb.start();
        awaitDatabase();
        identityProcess = new ProcessBuilder(
                        javaExecutable(),
                        "-Didentity.auth.enabled=true",
                        "-jar",
                        IDENTITY_JAR.toString(),
                        "--server.port=0",
                        "--spring.datasource.url=" + identityDb.getJdbcUrl(),
                        "--spring.datasource.username=" + identityDb.getUsername(),
                        "--spring.datasource.password=" + identityDb.getPassword(),
                        "--identity.auth.issuer=http://localhost:8080",
                        "--identity.auth.audience=tutornet-api",
                        "--identity.auth.key-id=c05-e2e",
                        "--identity.auth.private-key=" + tls.identityPrivateKey,
                        "--identity.auth.public-key=" + tls.identityPublicKey,
                        "--identity.auth.mail-from=identity@example.test",
                        "--identity.auth.verification-url=http://localhost:3000/verify-email",
                        "--identity.auth.reset-url=http://localhost:3000/reset-password",
                        "--identity.auth.mail-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
                        "--spring.mail.host=" + mailSink.getHost(),
                        "--spring.mail.port=" + mailSink.getMappedPort(1025),
                        "--platform.messaging.kafka.enabled=false",
                        "--platform.messaging.outbox.enabled=false",
                        "--tutornet.grpc.server.enabled=true",
                        "--tutornet.grpc.server.port=" + identityPort,
                        "--tutornet.grpc.server.certificate-chain=" + tls.serverCertificate,
                        "--tutornet.grpc.server.private-key=" + tls.serverKey,
                        "--tutornet.grpc.server.trust-certificate-collection=" + tls.caCertificate,
                        "--tutornet.grpc.server.allowed-client-identity=" + ALLOWED)
                .redirectErrorStream(true)
                .redirectOutput(identityLog.toFile())
                .start();
        awaitPort(identityPort);
        if (!identityProcess.isAlive()) {
            throw new IllegalStateException("Identity gRPC process exited before readiness; see " + identityLog);
        }
        seedIdentity();
    }

    @BeforeEach
    void beforeEach() {
        http = RestClient.builder().baseUrl("http://127.0.0.1:" + httpPort).build();
        if (!profilesSeeded) {
            seedProfiles();
            profilesSeeded = true;
        }
        when(jwtDecoder.decode(anyString())).thenAnswer(call -> Jwt.withTokenValue(call.getArgument(0))
                .header("alg", "none")
                .subject(call.getArgument(0))
                .claim("roles", List.of("LEARNER"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build());
    }

    @AfterAll
    static void stopIdentity() throws Exception {
        if (identityProcess != null) {
            identityProcess.destroy();
            if (!identityProcess.waitFor(10, TimeUnit.SECONDS)) identityProcess.destroyForcibly();
        }
        if (tlsDirectory != null)
            try (Stream<Path> paths = Files.walk(tlsDirectory)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                    }
                });
            }
        identityDb.stop();
    }

    @Test
    void enabledAccountWithMultipleRolesIsReadThroughActualIdentityServer() {
        ResponseEntity<String> response = get(multiRoleUser);
        printRaw("enabled", rawStatus(multiRoleUser));
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).contains(multiRoleUser.toString());
    }

    @Test
    void disabledAccountFailsClosedThroughProfileHttp() {
        ResponseEntity<String> response = get(disabledUser);
        printRaw("disabled", rawStatus(disabledUser));
        assertThat(response.getStatusCode().value()).isEqualTo(403);
    }

    @Test
    void missingAccountMapsToProviderNotFoundWithoutRestFallback() {
        UUID missing = UUID.randomUUID();
        ResponseEntity<String> response = get(missing);
        printRaw("missing", rawStatus(missing));
        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    private static void printRaw(String scenario, RawStatus raw) {
        System.out.println("C05 raw Identity status scenario=" + scenario + " code=" + raw.code + " description="
                + raw.description + " trailers=" + raw.trailerNames + " cause=" + raw.causeType);
    }

    private static RawStatus rawStatus(UUID user) {
        RawCapture capture = new RawCapture();
        ManagedChannel channel = null;
        try {
            var ssl = GrpcSslContexts.forClient()
                    .trustManager(tls.caCertificate.toFile())
                    .keyManager(tls.profileCertificate.toFile(), tls.profileKey.toFile())
                    .protocols("TLSv1.3", "TLSv1.2")
                    .build();
            channel = NettyChannelBuilder.forTarget("127.0.0.1:" + identityPort)
                    .sslContext(ssl)
                    .overrideAuthority("localhost")
                    .build();
            var stub = IdentityAccessServiceGrpc.newBlockingStub(ClientInterceptors.intercept(channel, capture));
            try {
                stub.getAccessContext(GetAccessContextRequest.newBuilder()
                        .setUserId(user.toString())
                        .build());
                capture.code = Status.Code.OK;
            } catch (StatusRuntimeException ex) {
                capture.code = ex.getStatus().getCode();
                capture.description = ex.getStatus().getDescription();
                capture.causeType = ex.getCause() == null
                        ? "none"
                        : ex.getCause().getClass().getName();
            }
            return new RawStatus(capture.code, capture.description, capture.trailerNames, capture.causeType);
        } catch (Exception ex) {
            return new RawStatus(
                    Status.Code.UNKNOWN,
                    ex.getMessage(),
                    capture.trailerNames,
                    ex.getClass().getName());
        } finally {
            if (channel != null) channel.shutdownNow();
        }
    }

    private static final class RawCapture implements ClientInterceptor {
        private Status.Code code = Status.Code.UNKNOWN;
        private String description;
        private String causeType = "none";
        private List<String> trailerNames = List.of();

        @Override
        public <ReqT, RespT> ClientCall<ReqT, RespT> interceptCall(
                MethodDescriptor<ReqT, RespT> method, CallOptions callOptions, Channel next) {
            return new io.grpc.ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, callOptions)) {
                @Override
                public void start(Listener<RespT> listener, Metadata headers) {
                    super.start(
                            new io.grpc.ForwardingClientCallListener.SimpleForwardingClientCallListener<>(listener) {
                                @Override
                                public void onClose(Status status, Metadata trailers) {
                                    code = status.getCode();
                                    description = status.getDescription();
                                    trailerNames = trailers.keys().stream()
                                            .filter(name -> !name.endsWith(Metadata.BINARY_HEADER_SUFFIX))
                                            .sorted(Comparator.naturalOrder())
                                            .toList();
                                    super.onClose(status, trailers);
                                }
                            },
                            headers);
                }
            };
        }
    }

    private record RawStatus(Status.Code code, String description, List<String> trailerNames, String causeType) {}

    private ResponseEntity<String> get(UUID user) {
        return http.get()
                .uri("/api/v1/profiles/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user)
                .accept(MediaType.APPLICATION_JSON)
                .exchange((request, response) -> new ResponseEntity<>(
                        new String(response.getBody().readAllBytes()),
                        response.getHeaders(),
                        response.getStatusCode()));
    }

    private static void seedIdentity() throws Exception {
        try (var c = DriverManager.getConnection(
                identityDb.getJdbcUrl(), identityDb.getUsername(), identityDb.getPassword())) {
            insertUser(c, enabledUser, "ACTIVE");
            insertUser(c, disabledUser, "DISABLED");
            insertUser(c, multiRoleUser, "ACTIVE");
            UUID learner = role(c, "LEARNER"), tutor = role(c, "TUTOR");
            assign(c, enabledUser, learner);
            assign(c, disabledUser, learner);
            assign(c, multiRoleUser, learner);
            assign(c, multiRoleUser, tutor);
        }
    }

    private void seedProfiles() {
        for (UUID user : List.of(enabledUser, disabledUser, multiRoleUser)) {
            profileJdbc.update(
                    "INSERT INTO user_profiles(id,user_id,full_name,created_at,updated_at) VALUES (?, ?, ?, now(), now()) ON CONFLICT (user_id) DO NOTHING",
                    UUID.randomUUID(),
                    user,
                    "E2E User");
        }
    }

    private static void insertUser(java.sql.Connection c, UUID user, String status) throws Exception {
        UUID account = UUID.randomUUID(), identifier = UUID.randomUUID();
        try (var u = c.prepareStatement(
                        "INSERT INTO users(id,status,created_at,updated_at) VALUES (?, ?, now(), now())");
                var a = c.prepareStatement(
                        "INSERT INTO accounts(id,user_id,provider,created_at,updated_at) VALUES (?, ?, 'LOCAL', now(), now())");
                var i = c.prepareStatement(
                        "INSERT INTO account_identifiers(id,account_id,identifier_type,identifier_value,identifier_normalized,verified_at,created_at,updated_at) VALUES (?, ?, 'EMAIL', ?, ?, now(), now(), now())")) {
            u.setObject(1, user);
            u.setString(2, status);
            u.executeUpdate();
            a.setObject(1, account);
            a.setObject(2, user);
            a.executeUpdate();
            i.setObject(1, identifier);
            i.setObject(2, account);
            i.setString(3, user + "@example.test");
            i.setString(4, user + "@example.test");
            i.executeUpdate();
        }
    }

    private static UUID role(java.sql.Connection c, String code) throws Exception {
        try (var s = c.prepareStatement("SELECT id FROM roles WHERE code=?")) {
            s.setString(1, code);
            try (var r = s.executeQuery()) {
                r.next();
                return r.getObject(1, UUID.class);
            }
        }
    }

    private static void assign(java.sql.Connection c, UUID user, UUID role) throws Exception {
        try (var s = c.prepareStatement("INSERT INTO user_roles(user_id,role_id,granted_at) VALUES (?, ?, now())")) {
            s.setObject(1, user);
            s.setObject(2, role);
            s.executeUpdate();
        }
    }

    private static void awaitPort(int port) throws Exception {
        Instant end = Instant.now().plusSeconds(120);
        while (Instant.now().isBefore(end)) {
            if (!identityProcess.isAlive()) {
                throw identityStartupFailure("Identity gRPC process exited before opening port " + port
                        + " with exit code " + identityProcess.exitValue());
            }
            try (var socket = new java.net.Socket("127.0.0.1", port)) {
                return;
            } catch (IOException ignored) {
                Thread.sleep(250);
            }
        }
        throw identityStartupFailure("Identity gRPC process did not open port " + port);
    }

    private static IllegalStateException identityStartupFailure(String reason) {
        return new IllegalStateException(reason + ". Sanitized Identity startup log:\n" + sanitizedIdentityLog());
    }

    private static String sanitizedIdentityLog() {
        if (!Files.isRegularFile(identityLog)) return "<startup log unavailable>";
        try {
            List<String> lines = Files.readAllLines(identityLog);
            StringBuilder excerpt = new StringBuilder();
            int start = Math.max(0, lines.size() - 40);
            for (int i = start; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.matches(
                        "(?i).*\\b(password|secret|private[-.]key|public[-.]key|certificate|trust|token)\\b.*")) {
                    continue;
                }
                line = line.replaceAll(
                        "(?i)([A-Za-z]:)?[/\\\\][^\\s\\\"']+\\.(pem|key|p12|crt|jks)", "<redacted-tls-path>");
                if (excerpt.length() + line.length() + 1 > 12000) break;
                excerpt.append(line).append(System.lineSeparator());
            }
            return excerpt.length() == 0 ? "<no safe startup log lines>" : excerpt.toString();
        } catch (IOException ex) {
            return "<startup log unreadable>";
        }
    }

    private static void awaitDatabase() throws Exception {
        Instant end = Instant.now().plusSeconds(45);
        while (Instant.now().isBefore(end)) {
            try (var c = DriverManager.getConnection(
                            identityDb.getJdbcUrl(), identityDb.getUsername(), identityDb.getPassword());
                    var s = c.createStatement();
                    var r = s.executeQuery("SELECT 1")) {
                if (r.next()) return;
            } catch (java.sql.SQLException ignored) {
                Thread.sleep(250);
            }
        }
        throw new IllegalStateException("Identity PostgreSQL was not ready before C04 launch");
    }

    private static String javaExecutable() {
        String executable = System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java";
        return Path.of(System.getProperty("java.home"), "bin", executable).toString();
    }

    private record Material(
            Path caCertificate,
            Path serverCertificate,
            Path serverKey,
            Path profileCertificate,
            Path profileKey,
            Path identityPrivateKey,
            Path identityPublicKey) {
        static Material create(Path dir) throws Exception {
            Path caStore = dir.resolve("ca.p12"),
                    serverStore = dir.resolve("server.p12"),
                    profileStore = dir.resolve("profile.p12");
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
                    "CN=E2E CA",
                    "-ext",
                    "bc=ca:true",
                    "-keystore",
                    caStore,
                    "-storetype",
                    "PKCS12",
                    "-storepass",
                    PASSWORD,
                    "-keypass",
                    PASSWORD);
            Path ca = dir.resolve("ca.crt");
            keytool("-exportcert", "-alias", "ca", "-keystore", caStore, "-storepass", PASSWORD, "-rfc", "-file", ca);
            leaf(dir, caStore, ca, serverStore, "server", "CN=localhost", "SAN=dns:localhost", "serverAuth");
            leaf(dir, caStore, ca, profileStore, "profile", "CN=Profile", "SAN=uri:" + ALLOWED, "clientAuth");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair identityKey = generator.generateKeyPair();
            Path identityPrivateKey = dir.resolve("identity-private.pem");
            Path identityPublicKey = dir.resolve("identity-public.pem");
            Files.writeString(
                    identityPrivateKey,
                    pem("PRIVATE KEY", identityKey.getPrivate().getEncoded()));
            Files.writeString(
                    identityPublicKey, pem("PUBLIC KEY", identityKey.getPublic().getEncoded()));
            return new Material(
                    ca,
                    pemCert(serverStore, "server", dir.resolve("server.pem")),
                    pemKey(serverStore, "server", dir.resolve("server-key.pem")),
                    pemCert(profileStore, "profile", dir.resolve("profile.pem")),
                    pemKey(profileStore, "profile", dir.resolve("profile-key.pem")),
                    identityPrivateKey,
                    identityPublicKey);
        }

        int reservePort() throws IOException {
            try (var s = new java.net.ServerSocket(0)) {
                return s.getLocalPort();
            }
        }

        private static void leaf(
                Path d, Path caStore, Path ca, Path store, String alias, String dn, String san, String eku)
                throws Exception {
            Path csr = d.resolve(alias + ".csr"), signed = d.resolve(alias + ".crt");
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
                    "ca",
                    "-keystore",
                    caStore,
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
                    ca);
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
        }

        private static Path pemCert(Path store, String alias, Path target) throws Exception {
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
            return target;
        }

        private static Path pemKey(Path store, String alias, Path target) throws Exception {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            try (InputStream in = Files.newInputStream(store)) {
                ks.load(in, PASSWORD.toCharArray());
            }
            PrivateKey key = (PrivateKey) ks.getKey(alias, PASSWORD.toCharArray());
            Files.writeString(target, pem("PRIVATE KEY", key.getEncoded()));
            return target;
        }

        private static String pem(String type, byte[] value) {
            return "-----BEGIN " + type + "-----\n"
                    + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(value) + "\n-----END " + type
                    + "-----\n";
        }

        private static void keytool(Object... args) throws Exception {
            var c = new java.util.ArrayList<String>();
            String executable = System.getProperty("os.name").toLowerCase().contains("win") ? "keytool.exe" : "keytool";
            c.add(Path.of(System.getProperty("java.home"), "bin", executable).toString());
            for (Object a : args) c.add(String.valueOf(a));
            Process p = new ProcessBuilder(c).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes());
            if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0)
                throw new IllegalStateException("keytool failed: " + out);
        }
    }
}
