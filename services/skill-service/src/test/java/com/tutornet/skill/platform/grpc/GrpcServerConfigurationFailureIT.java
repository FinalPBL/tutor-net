package com.tutornet.skill.platform.grpc;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.skill.SkillApplication;
import com.tutornet.skill.adapter.in.grpc.SkillValidationGrpcIT;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

class GrpcServerConfigurationFailureIT {
    @Test
    void enabledListenerWithMissingTlsMaterialFailsSpringStartupClosed() {
        assertThatThrownBy(() -> {
                    try (ConfigurableApplicationContext ignored = SpringApplication.run(
                            SkillApplication.class,
                            "--spring.profiles.active=test",
                            "--platform.messaging.kafka.enabled=false",
                            "--platform.messaging.outbox.enabled=false",
                            "--platform.messaging.inbox.enabled=false",
                            "--platform.idempotency.enabled=false",
                            "--spring.datasource.url=" + SkillValidationGrpcIT.POSTGRES.getJdbcUrl(),
                            "--spring.datasource.username=" + SkillValidationGrpcIT.POSTGRES.getUsername(),
                            "--spring.datasource.password=" + SkillValidationGrpcIT.POSTGRES.getPassword(),
                            "--tutornet.grpc.server.enabled=true",
                            "--tutornet.grpc.server.port=" + freePort(),
                            "--tutornet.grpc.server.certificate-chain=",
                            "--tutornet.grpc.server.private-key=",
                            "--tutornet.grpc.server.trust-certificate-collection=")) {
                        throw new AssertionError("Invalid TLS configuration unexpectedly started");
                    }
                })
                .hasRootCauseMessage("gRPC TLS material is required when the listener is enabled.");
    }

    private static int freePort() {
        try (var socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("Unable to allocate a test port", ex);
        }
    }
}
