package com.tutornet.identity.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.identity.IdentityApplication;
import com.tutornet.identity.adapter.in.grpc.IdentityAccessGrpcIT.Material;
import com.tutornet.identity.application.port.in.AccountOperations;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = IdentityApplication.class,
        properties = {
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=false",
            "platform.messaging.inbox.enabled=false",
            "platform.idempotency.enabled=false",
            "identity.auth.enabled=false",
            "tutornet.grpc.server.enabled=true"
        })
@ActiveProfiles("test")
class GrpcServerLifecycleIT {
    private static final String ALLOWED = "spiffe://tutornet/profile-service";
    private static final int PORT = freePort();
    private static final Path MATERIAL_DIRECTORY = createDirectory();
    private static final Material MATERIAL = createMaterial();

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private GrpcServerConfiguration.GrpcServerLifecycle lifecycle;

    @Autowired
    private ApplicationAvailability availability;

    @MockitoBean
    private AccountOperations accounts;

    private final UUID userId = UUID.randomUUID();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("tutornet.grpc.server.port", () -> PORT);
        registry.add("tutornet.grpc.server.certificate-chain", () -> MATERIAL.serverCert()
                .toString());
        registry.add(
                "tutornet.grpc.server.private-key", () -> MATERIAL.serverKey().toString());
        registry.add("tutornet.grpc.server.trust-certificate-collection", () -> MATERIAL.ca()
                .toString());
        registry.add("tutornet.grpc.server.allowed-client-identity", () -> ALLOWED);
        registry.add("tutornet.grpc.server.shutdown-timeout", () -> "1s");
    }

    @BeforeEach
    void context() {
        when(accounts.accessContext(userId))
                .thenReturn(new AccountOperations.AccessContext(userId, List.of("LEARNER"), true, 4));
    }

    @AfterAll
    static void cleanup() throws Exception {
        try (var paths = Files.walk(MATERIAL_DIRECTORY)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (Exception ignored) {
                }
            });
        }
    }

    @Test
    void springManagedListenerUsesTlsAndReportsReadiness() throws Exception {
        assertThat(lifecycle.isRunning()).isTrue();
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
        ManagedChannel channel = MATERIAL.channel(PORT, MATERIAL.profileClient());
        try {
            var response = IdentityAccessServiceGrpc.newBlockingStub(channel)
                    .getAccessContext(GetAccessContextRequest.newBuilder()
                            .setUserId(userId.toString())
                            .build());
            assertThat(response.getUserId()).isEqualTo(userId.toString());
            assertThat(response.getVersion()).isEqualTo(4);
        } finally {
            channel.shutdownNow();
        }
    }

    @Test
    void springManagedShutdownRefusesTrafficAndStopsCalls() throws Exception {
        ManagedChannel channel = MATERIAL.channel(PORT, MATERIAL.profileClient());
        lifecycle.stop();
        try {
            assertThat(lifecycle.isRunning()).isFalse();
            assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.REFUSING_TRAFFIC);
            assertThatThrownBy(() -> IdentityAccessServiceGrpc.newBlockingStub(channel)
                            .getAccessContext(GetAccessContextRequest.newBuilder()
                                    .setUserId(userId.toString())
                                    .build()))
                    .isInstanceOf(StatusRuntimeException.class)
                    .hasMessageContaining("UNAVAILABLE");
        } finally {
            channel.shutdownNow();
        }
    }

    private static int freePort() {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static Path createDirectory() {
        try {
            return Files.createTempDirectory("identity-grpc-lifecycle-");
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    private static Material createMaterial() {
        try {
            return Material.create(MATERIAL_DIRECTORY);
        } catch (Exception ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }
}
