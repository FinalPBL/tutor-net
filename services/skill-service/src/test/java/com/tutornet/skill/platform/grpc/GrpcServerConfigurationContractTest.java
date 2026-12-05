package com.tutornet.skill.platform.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GrpcServerConfigurationContractTest {
    @Test
    void acceptsEstablishedPluralAllowedClientIdentityEnvironmentName() throws Exception {
        String applicationYaml = Files.readString(Path.of("src/main/resources/application.yml"));

        assertThat(applicationYaml)
                .contains("allowed-client-identity: ${GRPC_ALLOWED_CLIENT_IDENTITIES:${GRPC_ALLOWED_CLIENT_IDENTITY:");
    }

    @Test
    void treatsPluralIdentityConfigurationAsExactIndividualIdentities() {
        assertThat(GrpcServerConfiguration.allowedClientIdentities(
                        " spiffe://tutornet/marketplace-service,spiffe://tutornet/skill-admin "))
                .isEqualTo(Set.of(
                        "spiffe://tutornet/marketplace-service", "spiffe://tutornet/skill-admin"));
    }
}
