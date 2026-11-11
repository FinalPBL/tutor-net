package com.tutornet.skill.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.protobuf.Empty;
import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.skill.adapter.in.grpc.SkillValidationGrpcIT;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=false",
            "platform.messaging.inbox.enabled=false",
            "platform.idempotency.enabled=false",
            "tutornet.grpc.server.enabled=true"
        })
@ActiveProfiles("test")
class GrpcServerLifecycleIT {
    private static final String ALLOWED = "spiffe://tutornet/marketplace-service";
    private static final int PORT = freePort();
    private static Path materialDirectory;
    private static SkillValidationGrpcIT.CertificateMaterial material;

    @Autowired
    private GrpcServerConfiguration.GrpcServerLifecycle lifecycle;

    @Autowired
    private ApplicationAvailability availability;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID activeSubject;
    private UUID activeGrade;

    static {
        try {
            materialDirectory = Files.createTempDirectory("skill-grpc-lifecycle-it-");
            material = SkillValidationGrpcIT.CertificateMaterial.create(materialDirectory);
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @AfterAll
    static void deleteCertificates() throws Exception {
        if (materialDirectory != null) {
            try (var files = Files.walk(materialDirectory)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (Exception ignored) {
                        // Best-effort cleanup for ephemeral test material.
                    }
                });
            }
        }
    }

    @DynamicPropertySource
    static void grpcProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SkillValidationGrpcIT.POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", SkillValidationGrpcIT.POSTGRES::getUsername);
        registry.add("spring.datasource.password", SkillValidationGrpcIT.POSTGRES::getPassword);
        registry.add("tutornet.grpc.server.port", () -> PORT);
        registry.add("tutornet.grpc.server.certificate-chain", () -> material.serverCertificate()
                .toString());
        registry.add("tutornet.grpc.server.private-key", () -> material.serverPrivateKey()
                .toString());
        registry.add("tutornet.grpc.server.trust-certificate-collection", () -> material.caCertificate()
                .toString());
        registry.add("tutornet.grpc.server.allowed-client-identity", () -> ALLOWED);
        registry.add("tutornet.grpc.server.shutdown-timeout", () -> "1s");
    }

    @BeforeEach
    void seedData() {
        activeSubject = UUID.randomUUID();
        activeGrade = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO subjects (id, code, name, description, status) VALUES (?, ?, ?, ?, 'ACTIVE')",
                activeSubject,
                "LIFECYCLE-" + activeSubject,
                "Lifecycle Subject",
                "test");
        jdbc.update(
                "INSERT INTO grades (id, code, name, status) VALUES (?, ?, ?, 'ACTIVE')",
                activeGrade,
                "LIFECYCLE-" + activeGrade,
                "Lifecycle Grade");
    }

    @Test
    void productionLifecycleAcceptsTrustedClientAndReportsReadiness() throws Exception {
        assertThat(lifecycle.isRunning()).isTrue();
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);

        ManagedChannel channel = channel(material.marketplaceClient());
        try {
            Empty result = SkillValidationServiceGrpc.newBlockingStub(channel).validateActiveSubjectGrade(request());
            assertThat(result).isEqualTo(Empty.getDefaultInstance());
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    void productionLifecycleShutdownRefusesTrafficAndStopsCalls() throws Exception {
        ManagedChannel channel = channel(material.marketplaceClient());
        try {
            lifecycle.stop();
            assertThat(lifecycle.isRunning()).isFalse();
            assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.REFUSING_TRAFFIC);
            assertThatThrownByCall(channel);
        } finally {
            channel.shutdownNow();
        }
    }

    private ManagedChannel channel(Path clientKeyStore) throws Exception {
        return NettyChannelBuilder.forAddress("127.0.0.1", PORT)
                .overrideAuthority("localhost")
                .sslContext(material.clientContext(clientKeyStore))
                .build();
    }

    private ValidateActiveSubjectGradeRequest request() {
        return ValidateActiveSubjectGradeRequest.newBuilder()
                .setSubjectId(activeSubject.toString())
                .setGradeId(activeGrade.toString())
                .build();
    }

    private void assertThatThrownByCall(ManagedChannel channel) {
        try {
            SkillValidationServiceGrpc.newBlockingStub(channel).validateActiveSubjectGrade(request());
            throw new AssertionError("The stopped listener accepted a new call");
        } catch (StatusRuntimeException ex) {
            assertThat(ex.getStatus().getCode()).isEqualTo(io.grpc.Status.Code.UNAVAILABLE);
        }
    }

    private static int freePort() {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Unable to allocate a test port", ex);
        }
    }
}
