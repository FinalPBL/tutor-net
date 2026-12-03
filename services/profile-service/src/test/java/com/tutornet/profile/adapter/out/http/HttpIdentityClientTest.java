package com.tutornet.profile.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class HttpIdentityClientTest {
    @Test
    void rejectsRemotePlaintextIdentityEndpoint() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HttpIdentityClient(
                        RestClient.create(), "http://identity.example.internal", "profile-service", "secret"));
    }

    @Test
    void rejectsIdentityEndpointWithEmbeddedCredentials() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HttpIdentityClient(
                        RestClient.create(),
                        "https://profile:secret@identity.example.internal",
                        "profile-service",
                        "secret"));
    }
}
