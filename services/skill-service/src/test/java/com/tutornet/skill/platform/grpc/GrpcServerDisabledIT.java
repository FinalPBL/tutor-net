package com.tutornet.skill.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.skill.adapter.in.grpc.SkillValidationGrpcIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=false",
            "platform.messaging.inbox.enabled=false",
            "platform.idempotency.enabled=false",
            "tutornet.grpc.server.enabled=false",
            "tutornet.grpc.server.certificate-chain=",
            "tutornet.grpc.server.private-key=",
            "tutornet.grpc.server.trust-certificate-collection="
        })
@ActiveProfiles("test")
class GrpcServerDisabledIT {
    @Autowired
    private GrpcServerConfiguration.GrpcServerLifecycle lifecycle;

    @Autowired
    private ApplicationAvailability availability;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SkillValidationGrpcIT.POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", SkillValidationGrpcIT.POSTGRES::getUsername);
        registry.add("spring.datasource.password", SkillValidationGrpcIT.POSTGRES::getPassword);
    }

    @Test
    void disabledListenerDoesNotRequireTlsAndApplicationIsReady() {
        assertThat(lifecycle.isRunning()).isFalse();
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
    }
}
