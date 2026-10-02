package com.tutornet.identity.adapter.out.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.identity.identity.domain.PasswordAlgorithm;
import org.junit.jupiter.api.Test;

class BCryptPasswordHasherTests {
    @Test
    void encodeAtCost12WithUniqueSaltAndVerifyBothHashes() {
        var hasher = new BCryptPasswordHasher();
        String password = "a gentle purple cloud";
        var first = hasher.encode(password);
        var second = hasher.encode(password);

        assertThat(first.algorithm()).isEqualTo(PasswordAlgorithm.BCRYPT);
        assertThat(first.hash()).startsWith("$2a$12$").isNotEqualTo(password).isNotEqualTo(second.hash());
        assertThat(second.hash()).startsWith("$2a$12$");
        assertThat(hasher.matches(password, first)).isTrue();
        assertThat(hasher.matches(password, second)).isTrue();
        assertThat(hasher.matches("a different long phrase", first)).isFalse();
        assertThat(first.toString()).doesNotContain(password, first.hash());
    }
}
