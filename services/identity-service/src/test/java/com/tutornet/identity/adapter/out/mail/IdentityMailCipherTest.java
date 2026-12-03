package com.tutornet.identity.adapter.out.mail;

import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityMailCipherTest {
    @Test
    void ciphertextIsRandomizedAuthenticatedAndBoundToRow() {
        var cipher = new IdentityMailCipher("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        UUID id = UUID.randomUUID();
        byte[] clear = "sensitive-token".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = cipher.encrypt(id, clear);
        assertThat(encrypted).isNotEqualTo(cipher.encrypt(id, clear));
        assertThat(cipher.decrypt(id, encrypted)).isEqualTo(clear);
        assertThatThrownBy(() -> cipher.decrypt(UUID.randomUUID(), encrypted))
                .isInstanceOf(IllegalStateException.class);
        encrypted[encrypted.length - 1] ^= 1;
        assertThatThrownBy(() -> cipher.decrypt(id, encrypted)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new IdentityMailCipher("short")).isInstanceOf(IllegalArgumentException.class);
    }
}
