package com.tutornet.profile.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

class ProfileTechnicalConfigurationTest {
    @Test
    void platformMapperFlattensProblemExtensionsAndUsesIsoTime() throws Exception {
        var mapper = new ProfileTechnicalConfiguration().legacyPlatformMapper();
        var problem = ProblemDetail.forStatusAndDetail(
                org.springframework.http.HttpStatus.UNAUTHORIZED, "Authentication required");
        problem.setProperty("code", "UNAUTHORIZED");
        problem.setProperty("timestamp", Instant.parse("2026-09-21T00:00:00Z"));
        var json = mapper.readTree(mapper.writeValueAsString(problem));
        assertThat(json.path("code").asText()).isEqualTo("UNAUTHORIZED");
        assertThat(json.path("timestamp").asText()).isEqualTo("2026-09-21T00:00:00Z");
        assertThat(json.has("properties")).isFalse();
    }
}
