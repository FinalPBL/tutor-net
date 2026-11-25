package com.tutornet.marketplace.platform.grpc;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.marketplace.platform.configuration.SkillGrpcClientProperties;
import com.tutornet.marketplace.platform.web.error.ConfigurationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class SkillGrpcClientConfigurationTest {
    private final SkillGrpcClientConfiguration configuration = new SkillGrpcClientConfiguration();

    @Test
    void enabledClientRejectsPlaintextTargetBeforeOpeningAChannel() {
        var properties = new SkillGrpcClientProperties(
                true,
                "http://skill-service:9090",
                "",
                "client.crt",
                "client.key",
                "ca.crt",
                "spiffe://tutornet/marketplace-service",
                Duration.ofSeconds(2),
                2);

        assertThatThrownBy(() -> configuration.skillValidationClient(properties))
                .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void enabledClientRejectsMissingMutualTlsMaterial() {
        var properties = new SkillGrpcClientProperties(
                true,
                "skill-service:9090",
                "",
                "",
                "",
                "",
                "spiffe://tutornet/marketplace-service",
                Duration.ofSeconds(2),
                2);

        assertThatThrownBy(() -> configuration.skillValidationClient(properties))
                .isInstanceOf(ConfigurationException.class);
    }
}
