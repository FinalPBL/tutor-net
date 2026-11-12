package com.tutornet.identity.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.identity.IdentityApplication;
import com.tutornet.identity.application.port.in.AccountOperations;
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
            "tutornet.grpc.server.enabled=false",
            "tutornet.grpc.server.certificate-chain=",
            "tutornet.grpc.server.private-key=",
            "tutornet.grpc.server.trust-certificate-collection="
        })
@ActiveProfiles("test")
class GrpcServerDisabledIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private GrpcServerConfiguration.GrpcServerLifecycle lifecycle;

    @Autowired
    private ApplicationAvailability availability;

    @MockitoBean
    private AccountOperations accounts;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void disabledListenerDoesNotRequireTlsAndApplicationIsReady() {
        assertThat(lifecycle.isRunning()).isFalse();
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
    }
}
