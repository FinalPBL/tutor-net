package com.tutornet.skill.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.protobuf.Empty;
import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.skill.application.port.in.GradeServicePort;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import com.tutornet.skill.platform.grpc.GrpcServerConfiguration;
import com.tutornet.skill.platform.grpc.GrpcServerMetrics;
import com.tutornet.skill.platform.grpc.GrpcServerProperties;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.ClientAuth;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContextBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(
        properties = {
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=false",
            "platform.messaging.inbox.enabled=false",
            "platform.idempotency.enabled=false",
            "tutornet.grpc.server.enabled=false"
        })
@ActiveProfiles("test")
@org.junit.jupiter.api.TestInstance(org.junit.jupiter.api.TestInstance.Lifecycle.PER_CLASS)
public class SkillValidationGrpcIT {
    private static final String PASSWORD = "changeit";
    private static final String ALLOWED = "spiffe://tutornet/marketplace-service";

    public static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:18-alpine"));

    static {
        POSTGRES.start();
    }

    private static Path materialDirectory;
    private static CertificateMaterial material;

    @Autowired
    private SkillValidationGrpcService service;

    @Autowired
    private GrpcServerMetrics metrics;

    @Autowired
    private SubjectServicePort subjects;

    @Autowired
    private GradeServicePort grades;

    private Server server;
    private UUID activeSubject;
    private UUID activeGrade;

    @BeforeAll
    static void createCertificates() throws Exception {
        materialDirectory = Files.createTempDirectory("skill-grpc-it-");
        material = CertificateMaterial.create(materialDirectory);
    }

    @AfterAll
    static void deleteCertificates() throws IOException {
        if (materialDirectory != null) {
            try (var files = Files.walk(materialDirectory)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                        // Best-effort cleanup for ephemeral test material.
                    }
                });
            }
        }
    }

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @BeforeAll
    void seedData() {
        var subject = subjects.createSubject("GRPC-" + UUID.randomUUID(), "gRPC Subject", "test");
        var grade = grades.createGrade("GRPC-" + UUID.randomUUID(), "gRPC Grade");
        activeSubject = subject.getId();
        activeGrade = grade.getId();
    }

    @Test
    void trustedMarketplaceClientUsesRealTlsAndPostgres() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.client(ALLOWED));
        try {
            SkillValidationServiceGrpc.SkillValidationServiceBlockingStub stub =
                    SkillValidationServiceGrpc.newBlockingStub(channel);
            Empty result = stub.validateActiveSubjectGrade(request(activeSubject, activeGrade));
            assertThat(result).isEqualTo(Empty.getDefaultInstance());
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void unauthenticatedClientCannotHandshake() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.clientWithoutCertificate());
        try {
            assertThatThrownBy(() -> SkillValidationServiceGrpc.newBlockingStub(channel)
                            .validateActiveSubjectGrade(request(activeSubject, activeGrade)))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(error ->
                            ((StatusRuntimeException) error).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void untrustedCertificateCannotHandshake() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.untrustedClient);
        try {
            assertThatThrownBy(() -> SkillValidationServiceGrpc.newBlockingStub(channel)
                            .validateActiveSubjectGrade(request(activeSubject, activeGrade)))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(error ->
                            ((StatusRuntimeException) error).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void missingOrWrongUriSanIsDeniedAfterTlsAuthentication() throws Exception {
        startServer();
        for (Path client : List.of(material.missingUriClient, material.unauthorizedClient)) {
            ManagedChannel channel = channel(client);
            try {
                assertThatThrownBy(() -> SkillValidationServiceGrpc.newBlockingStub(channel)
                                .validateActiveSubjectGrade(request(activeSubject, activeGrade)))
                        .isInstanceOf(StatusRuntimeException.class)
                        .extracting(error ->
                                ((StatusRuntimeException) error).getStatus().getCode())
                        .isEqualTo(Status.Code.PERMISSION_DENIED);
            } finally {
                channel.shutdownNow();
            }
        }
        stopServer();
    }

    @Test
    void plaintextClientCannotUseTlsListener() throws Exception {
        startServer();
        ManagedChannel channel = io.grpc.ManagedChannelBuilder.forAddress("127.0.0.1", server.getPort())
                .usePlaintext()
                .build();
        try {
            assertThatThrownBy(() -> SkillValidationServiceGrpc.newBlockingStub(channel)
                            .validateActiveSubjectGrade(request(activeSubject, activeGrade)))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(error ->
                            ((StatusRuntimeException) error).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void malformedUnknownAndInactiveReferencesUseStableStatuses() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.client(ALLOWED));
        try {
            var stub = SkillValidationServiceGrpc.newBlockingStub(channel);
            assertStatus(stub, request("bad", activeGrade.toString()), Status.Code.INVALID_ARGUMENT);
            assertStatus(stub, request(UUID.randomUUID(), activeGrade), Status.Code.NOT_FOUND);
            var inactive =
                    subjects.updateSubject(activeSubject, null, null, false).getId();
            assertThat(inactive).isEqualTo(activeSubject);
            assertStatus(stub, request(activeSubject, activeGrade), Status.Code.FAILED_PRECONDITION);
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void expiredDeadlineStopsBeforeValidationWork() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.client(ALLOWED));
        try {
            var stub = SkillValidationServiceGrpc.newBlockingStub(channel).withDeadlineAfter(1, TimeUnit.NANOSECONDS);
            assertStatus(stub, request(activeSubject, activeGrade), Status.Code.DEADLINE_EXCEEDED);
        } finally {
            channel.shutdownNow();
            stopServer();
        }
    }

    @Test
    void gracefulShutdownStopsAcceptingNewCalls() throws Exception {
        startServer();
        ManagedChannel channel = channel(material.client(ALLOWED));
        stopServer();
        try {
            assertThatThrownBy(() -> SkillValidationServiceGrpc.newBlockingStub(channel)
                            .validateActiveSubjectGrade(request(activeSubject, activeGrade)))
                    .isInstanceOf(StatusRuntimeException.class)
                    .extracting(error ->
                            ((StatusRuntimeException) error).getStatus().getCode())
                    .isEqualTo(Status.Code.UNAVAILABLE);
        } finally {
            channel.shutdownNow();
        }
    }

    private void startServer() throws Exception {
        var properties = new GrpcServerProperties(true, 0, "", "", "", ALLOWED, Duration.ofSeconds(2));
        var ssl = material.serverContext();
        server = io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder.forPort(0)
                .sslContext(ssl)
                .addService(ServerInterceptors.intercept(
                        service, new GrpcServerConfiguration.AuthorizationInterceptor(properties, metrics)))
                .build()
                .start();
    }

    private void stopServer() throws InterruptedException {
        if (server != null) {
            server.shutdown().awaitTermination(2, TimeUnit.SECONDS);
            server = null;
        }
    }

    private ManagedChannel channel(Path clientKeyStore) throws Exception {
        var builder =
                NettyChannelBuilder.forAddress("127.0.0.1", server.getPort()).overrideAuthority("localhost");
        if (clientKeyStore.equals(material.caCertificate)) {
            builder.sslContext(GrpcSslContexts.forClient()
                    .trustManager(material.caCertificate.toFile())
                    .build());
        } else {
            builder.sslContext(material.clientContext(clientKeyStore));
        }
        return builder.build();
    }

    private static ValidateActiveSubjectGradeRequest request(UUID subject, UUID grade) {
        return request(subject.toString(), grade.toString());
    }

    private static ValidateActiveSubjectGradeRequest request(String subject, String grade) {
        return ValidateActiveSubjectGradeRequest.newBuilder()
                .setSubjectId(subject)
                .setGradeId(grade)
                .build();
    }

    private static void assertStatus(
            SkillValidationServiceGrpc.SkillValidationServiceBlockingStub stub,
            ValidateActiveSubjectGradeRequest request,
            Status.Code expected) {
        assertThatThrownBy(() -> stub.validateActiveSubjectGrade(request))
                .isInstanceOf(StatusRuntimeException.class)
                .extracting(
                        error -> ((StatusRuntimeException) error).getStatus().getCode())
                .isEqualTo(expected);
    }

    public static record CertificateMaterial(
            Path caCertificate,
            Path server,
            Path serverCertificate,
            Path serverPrivateKey,
            Path marketplaceClient,
            Path untrustedClient,
            Path missingUriClient,
            Path unauthorizedClient,
            Path wrongCaCertificate,
            Path directory) {
        public static CertificateMaterial create(Path directory) throws Exception {
            Path ca = directory.resolve("ca.p12");
            Path caCertificate = directory.resolve("ca.crt");
            Path wrongCa = directory.resolve("wrong-ca.p12");
            Path wrongCaCertificate = directory.resolve("wrong-ca.crt");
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
                    "CN=C02 Test CA",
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
            exportCertificate(ca, "ca", caCertificate);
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
                    "CN=C02 Wrong CA",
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
            exportCertificate(wrongCa, "wrong-ca", wrongCaCertificate);

            Path server = leaf(
                    directory,
                    ca,
                    caCertificate,
                    "server",
                    "CN=localhost",
                    "SAN=dns:localhost",
                    "serverAuth",
                    caCertificate);
            Path serverCertificate = directory.resolve("server.pem");
            Path serverPrivateKey = directory.resolve("server-key.pem");
            writePem(server, "server", serverCertificate, serverPrivateKey);
            Path marketplace = leaf(
                    directory,
                    ca,
                    caCertificate,
                    "marketplace",
                    "CN=Marketplace",
                    "SAN=uri:" + ALLOWED,
                    "clientAuth",
                    caCertificate);
            Path untrusted = leaf(
                    directory,
                    wrongCa,
                    wrongCaCertificate,
                    "untrusted",
                    "CN=Untrusted",
                    "SAN=uri:" + ALLOWED,
                    "clientAuth",
                    wrongCaCertificate);
            Path missingUri = leaf(
                    directory,
                    ca,
                    caCertificate,
                    "missing-uri",
                    "CN=Missing URI",
                    "SAN=dns:client",
                    "clientAuth",
                    caCertificate);
            Path unauthorized = leaf(
                    directory,
                    ca,
                    caCertificate,
                    "unauthorized",
                    "CN=Other",
                    "SAN=uri:spiffe://tutornet/other-service",
                    "clientAuth",
                    caCertificate);
            return new CertificateMaterial(
                    caCertificate,
                    server,
                    serverCertificate,
                    serverPrivateKey,
                    marketplace,
                    untrusted,
                    missingUri,
                    unauthorized,
                    wrongCaCertificate,
                    directory);
        }

        Path client(String identity) {
            return marketplaceClient;
        }

        Path clientWithoutCertificate() {
            return caCertificate;
        }

        SslContext serverContext() throws Exception {
            return GrpcSslContexts.configure(SslContextBuilder.forServer(keyManagers(server)))
                    .trustManager(caCertificate.toFile())
                    .clientAuth(ClientAuth.REQUIRE)
                    .protocols("TLSv1.3", "TLSv1.2")
                    .build();
        }

        public SslContext clientContext(Path keyStore) throws Exception {
            return GrpcSslContexts.forClient()
                    .trustManager(caCertificate.toFile())
                    .keyManager(keyManagers(keyStore))
                    .build();
        }

        private static KeyManagerFactory keyManagers(Path keyStore) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream input = Files.newInputStream(keyStore)) {
                store.load(input, PASSWORD.toCharArray());
            }
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store, PASSWORD.toCharArray());
            return factory;
        }

        private static void writePem(Path keyStore, String alias, Path certificate, Path privateKey) throws Exception {
            KeyStore store = KeyStore.getInstance("PKCS12");
            try (InputStream input = Files.newInputStream(keyStore)) {
                store.load(input, PASSWORD.toCharArray());
            }
            X509Certificate leaf = (X509Certificate) store.getCertificate(alias);
            PrivateKey key = (PrivateKey) store.getKey(alias, PASSWORD.toCharArray());
            Files.writeString(certificate, pem("CERTIFICATE", leaf.getEncoded()));
            Files.writeString(privateKey, pem("PRIVATE KEY", key.getEncoded()));
        }

        private static String pem(String type, byte[] value) {
            String encoded = Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(value);
            return "-----BEGIN " + type + "-----\n" + encoded + "\n-----END " + type + "-----\n";
        }

        private static Path leaf(
                Path directory,
                Path ca,
                Path caCertificate,
                String alias,
                String dn,
                String san,
                String eku,
                Path ignored)
                throws Exception {
            Path store = directory.resolve(alias + ".p12");
            Path csr = directory.resolve(alias + ".csr");
            Path signed = directory.resolve(alias + ".crt");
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
                    ca == null ? "ca" : (ca.getFileName().toString().startsWith("wrong") ? "wrong-ca" : "ca"),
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
                    caCertificate);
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

        private static void keytool(Object... arguments) throws Exception {
            List<String> command = new ArrayList<>();
            command.add(
                    Path.of(System.getProperty("java.home"), "bin", "keytool").toString());
            for (Object argument : arguments) command.add(String.valueOf(argument));
            Process process =
                    new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IllegalStateException("keytool failed: " + output);
            }
        }
    }
}
