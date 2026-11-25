package com.tutornet.identity.adapter.out.security;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InternalServiceSecretEncoderTest {
    @Test
    void acceptsOnlyMatchingServiceSecretsAndRejectsHumanPasswordsAndMalformedHashes() {
        var encoder = new InternalServiceSecretEncoder();
        String credential = "a".repeat(43), hash = encoder.encode(credential);
        assertThat(encoder.matches(credential, hash)).isTrue();
        assertThat(encoder.matches("b".repeat(43), hash)).isFalse();
        assertThat(encoder.matches("short", encoder.encode("short"))).isFalse();
        assertThat(encoder.matches(credential, "{sha256}broken")).isFalse();
    }
}
