package com.tutornet.identity.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordPolicyTests {
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "               ", "\u00a0\u2003", "abcdefghijklmn", "😀"})
    void rejectMissingBlankAndShortPasswords(String raw) {
        assertThatThrownBy(() -> PasswordPolicy.validateNewPassword(raw)).isInstanceOf(InvalidPasswordException.class);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "abcdefghijklmno",
                "ABCDEFGHIJKLMNO",
                "123456789012345",
                "!!!!!!!!!!!!!!!",
                "a gentle purple cloud",
                "  abcdefghijklmno  ",
                "漢字密碼是一個足夠長的安全通行詞"
            })
    void acceptWithoutCompositionRequirementsAndPreserveSpaces(String raw) {
        assertThat(PasswordPolicy.validateNewPassword(raw)).isEqualTo(raw);
    }

    @Test
    void countSupplementaryCharactersAsSingleCodePoints() {
        assertThatThrownBy(() -> PasswordPolicy.validateNewPassword("😀".repeat(14)))
                .isInstanceOfSatisfying(InvalidPasswordException.class, error -> assertThat(error.getReason())
                        .isEqualTo(InvalidPasswordException.Reason.TOO_SHORT));
        assertThat(PasswordPolicy.validateNewPassword("😀".repeat(15))).isEqualTo("😀".repeat(15));
    }

    @Test
    void normalizeBeforeMeasuringCodePointsAndBytes() {
        String decomposed = "e\u0301".repeat(15);
        assertThat(PasswordPolicy.validateNewPassword(decomposed)).isEqualTo("é".repeat(15));
        assertThat(PasswordPolicy.prepareVerificationCandidate(decomposed)).isEqualTo("é".repeat(15));
        assertThatThrownBy(() -> PasswordPolicy.validateNewPassword("e\u0301".repeat(14)))
                .isInstanceOf(InvalidPasswordException.class);
        // Raw UTF-8 is 108 bytes; NFC is exactly 72 bytes.
        assertThat(PasswordPolicy.validateNewPassword("e\u0301".repeat(36))).isEqualTo("é".repeat(36));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "é", "😀"})
    void enforceUtf8BoundaryWithoutTruncation(String character) {
        int count = 72 / character.getBytes(StandardCharsets.UTF_8).length;
        String maximum = character.repeat(count);
        assertThat(PasswordPolicy.validateNewPassword(maximum)).isEqualTo(maximum);
        assertThatThrownBy(() -> PasswordPolicy.validateNewPassword(maximum + character))
                .isInstanceOfSatisfying(InvalidPasswordException.class, error -> assertThat(error.getReason())
                        .isEqualTo(InvalidPasswordException.Reason.TOO_LONG));
        assertThatThrownBy(() -> PasswordPolicy.prepareVerificationCandidate(maximum + character))
                .isInstanceOf(InvalidPasswordException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u0000", "\n", "\t", "\u007f", "\u0085", "\uD800", "\uDC00", "\uD800x"})
    void rejectControlsAndMalformedSurrogatesWithoutLeakingSecrets(String invalid) {
        String password = "secret passphrase" + invalid;
        assertThatThrownBy(() -> PasswordPolicy.validateNewPassword(password))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessageNotContaining("secret");
        assertThatThrownBy(() -> PasswordPolicy.prepareVerificationCandidate(password))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessageNotContaining("secret");
    }

    @Test
    void verificationDoesNotReapplyNewPasswordMinimum() {
        assertThat(PasswordPolicy.prepareVerificationCandidate("short")).isEqualTo("short");
    }
}
