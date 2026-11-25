package com.tutornet.identity.auth;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.identity.application.usecase.AuthFailure;
import org.junit.jupiter.api.Test;

class GoogleIdTokenVerifierTest {
    @Test
    void validatesSignedGoogleProofAndRejectsUntrustedClaims() {
        var verifier = GoogleTokenFixture.verifier();
        assertThat(verifier.verify(GoogleTokenFixture.token("subject", "test@gmail.com"))
                        .subject())
                .isEqualTo("subject");
        for (String token : java.util.List.of(
                GoogleTokenFixture.token(
                        "subject",
                        "test@gmail.com",
                        "other",
                        "https://accounts.google.com",
                        true,
                        300,
                        GoogleTokenFixture.KEY),
                GoogleTokenFixture.token(
                        "subject",
                        "test@gmail.com",
                        "test-client",
                        "https://attacker.test",
                        true,
                        300,
                        GoogleTokenFixture.KEY),
                GoogleTokenFixture.token(
                        "subject",
                        "test@gmail.com",
                        "test-client",
                        "https://accounts.google.com",
                        false,
                        300,
                        GoogleTokenFixture.KEY),
                GoogleTokenFixture.token(
                        "subject",
                        "test@gmail.com",
                        "test-client",
                        "https://accounts.google.com",
                        true,
                        -120,
                        GoogleTokenFixture.KEY),
                GoogleTokenFixture.token(
                        "subject",
                        "test@gmail.com",
                        "test-client",
                        "https://accounts.google.com",
                        true,
                        300,
                        GoogleTokenFixture.key()),
                "invalid")) {
            assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(AuthFailure.class);
        }
    }

    @Test
    void missingClientConfigurationFailsClosed() {
        var verifier = new com.tutornet.identity.adapter.out.security.GoogleIdTokenVerifier(
                t -> {
                    throw new AssertionError("Must not fetch keys");
                },
                java.util.Set.of(),
                java.time.Clock.systemUTC());
        assertThatThrownBy(() -> verifier.verify("token"))
                .isInstanceOfSatisfying(
                        AuthFailure.class, e -> assertThat(e.code()).isEqualTo(AuthFailure.Code.GOOGLE_UNAVAILABLE));
    }
}
