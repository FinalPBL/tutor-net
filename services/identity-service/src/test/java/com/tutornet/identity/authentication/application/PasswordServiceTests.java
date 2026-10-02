package com.tutornet.identity.authentication.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.identity.adapter.out.security.BCryptPasswordHasher;
import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.identity.domain.*;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordServiceTests {
    private static final String PASSWORD = "a gentle purple cloud";
    private static final Instant NOW = Instant.parse("2026-09-21T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final PasswordHasher HASHER = new BCryptPasswordHasher();
    private static final PasswordService SERVICE = new PasswordService(HASHER, CLOCK);
    private static final EncodedPassword ENCODED = SERVICE.encodeNewPassword(PASSWORD);

    // Simulate corrupt database state without invoking debug-logging reflection helpers.
    private static void corruptField(PasswordCredential credential, String name, Object value) {
        try {
            var field = PasswordCredential.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(credential, value);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Unable to construct corrupt credential fixture");
        }
    }

    private Account account(AccountProvider provider) {
        return new Account(new User(UserStatus.ACTIVE), provider, null);
    }

    private PasswordCredential credential() {
        return PasswordCredential.create(account(AccountProvider.LOCAL), ENCODED, NOW);
    }

    @Test
    void verifyCanonicalEquivalentUnicodeAndPreserveSignificantSpaces() {
        var credential = SERVICE.createCredential(account(AccountProvider.LOCAL), "  " + "e\u0301".repeat(15) + " ");
        assertThat(SERVICE.matches("  " + "é".repeat(15) + " ", credential)).isTrue();
        assertThat(SERVICE.matches("  " + "e\u0301".repeat(15) + " ", credential))
                .isTrue();
        assertThat(SERVICE.matches("é".repeat(15), credential)).isFalse();
    }

    @Test
    void createLocalCredentialWithInjectedTimeAndNoRawPasswordField() {
        var account = account(AccountProvider.LOCAL);
        var credential = SERVICE.createCredential(account, PASSWORD);
        assertThat(credential.getAccount()).isSameAs(account);
        assertThat(credential.getPasswordChangedAt()).isEqualTo(NOW);
        assertThat(credential.getPasswordAlgorithm()).isEqualTo(PasswordAlgorithm.BCRYPT);
        assertThat(credential.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(SERVICE.matches(PASSWORD, credential)).isTrue();
        assertThat(PasswordCredential.class.getConstructors()).isEmpty();
        assertThat(EncodedPassword.class.getConstructors()).isEmpty();
        assertThat(Modifier.isFinal(EncodedPassword.class.getModifiers())).isTrue();
        assertThat(credential.toString()).doesNotContain(PASSWORD, credential.getPasswordHash());
        assertThat(ENCODED.toString()).doesNotContain(PASSWORD, ENCODED.hash());
    }

    @ParameterizedTest
    @EnumSource(
            value = AccountProvider.class,
            names = {"GOOGLE", "APPLE", "FACEBOOK"})
    void rejectExternalProvidersBeforeHashingAndInEntityFactory(AccountProvider provider) {
        PasswordHasher hasher = mock(PasswordHasher.class);
        var service = new PasswordService(hasher, CLOCK);
        assertThatThrownBy(() -> service.createCredential(account(provider), PASSWORD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(PASSWORD);
        verifyNoInteractions(hasher);
        assertThatThrownBy(() -> PasswordCredential.create(account(provider), ENCODED, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "               ", "bad\npassword", "\uD800", "\uDC00"})
    void invalidCandidateReturnsFalseWithoutCallingHasher(String candidate) {
        PasswordHasher hasher = mock(PasswordHasher.class);
        assertThat(new PasswordService(hasher, CLOCK).matches(candidate, credential()))
                .isFalse();
        verifyNoInteractions(hasher);
    }

    @Test
    void rejectOversizedCandidateRatherThanMatchingItsPrefix() {
        var credential = SERVICE.createCredential(account(AccountProvider.LOCAL), "a".repeat(72));
        assertThat(SERVICE.matches("a".repeat(72), credential)).isTrue();
        assertThat(SERVICE.matches("a".repeat(73), credential)).isFalse();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "plaintext secret", "$2a$12$invalid", "{noop}password"})
    void malformedStoredHashIsInternalErrorEvenForInvalidCandidate(String hash) {
        var credential = credential();
        corruptField(credential, "passwordHash", hash);
        PasswordHasher hasher = mock(PasswordHasher.class);
        assertThatThrownBy(() -> new PasswordService(hasher, CLOCK).matches(null, credential))
                .isInstanceOf(InvalidStoredCredentialException.class)
                .hasMessage("Invalid stored password credential")
                .hasNoCause();
        verifyNoInteractions(hasher);
    }

    @Test
    void rejectCorruptBcryptCostAlphabetAndPadding() {
        for (String hash : new String[] {
            ENCODED.hash().replace("$12$", "$03$"),
            ENCODED.hash().replace("$12$", "$32$"),
            ENCODED.hash().replace("$2a$", "$2x$"),
            ENCODED.hash().substring(0, 59) + "!",
            ENCODED.hash().substring(0, 59) + "B"
        }) {
            var credential = credential();
            corruptField(credential, "passwordHash", hash);
            assertThatThrownBy(() -> SERVICE.matches(PASSWORD, credential))
                    .isInstanceOf(InvalidStoredCredentialException.class)
                    .hasMessage("Invalid stored password credential");
        }
    }

    @Test
    void rejectMissingAlgorithmOwnerTimeOrCredential() {
        for (String field : new String[] {"passwordAlgorithm", "account", "passwordChangedAt"}) {
            var credential = credential();
            corruptField(credential, field, null);
            assertThatThrownBy(() -> SERVICE.matches(PASSWORD, credential))
                    .isInstanceOf(InvalidStoredCredentialException.class);
        }
        var external = credential();
        corruptField(external, "account", account(AccountProvider.GOOGLE));
        assertThatThrownBy(() -> SERVICE.matches(PASSWORD, external))
                .isInstanceOf(InvalidStoredCredentialException.class);
        assertThatThrownBy(() -> SERVICE.matches(PASSWORD, null)).isInstanceOf(InvalidStoredCredentialException.class);
    }

    @Test
    void normalizeCandidateButNeverStoredHashOrEncodeDuringVerification() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        var credential = credential();
        when(hasher.matches(
                        eq("é".repeat(15)), argThat(encoded -> encoded.hash().equals(ENCODED.hash()))))
                .thenReturn(true);
        assertThat(new PasswordService(hasher, CLOCK).matches("e\u0301".repeat(15), credential))
                .isTrue();
        verify(hasher)
                .matches(eq("é".repeat(15)), argThat(encoded -> encoded.hash().equals(ENCODED.hash())));
        verifyNoMoreInteractions(hasher);
    }

    @Test
    void doNotApplyNewPasswordMinimumDuringVerification() {
        var credential = credential();
        corruptField(credential, "passwordHash", HASHER.encode("short").hash());
        assertThat(SERVICE.matches("short", credential)).isTrue();
    }

    @Test
    void rejectInvalidNewPasswordBeforeEncoding() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        assertThatThrownBy(() -> new PasswordService(hasher, CLOCK).encodeNewPassword("short"))
                .isInstanceOf(InvalidPasswordException.class)
                .hasMessageNotContaining("short");
        verifyNoInteractions(hasher);
    }

    @Test
    void sanitizeHasherFormatErrorsWithoutRetainingSecretCause() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        when(hasher.matches(eq(PASSWORD), any(EncodedPassword.class)))
                .thenThrow(new IllegalArgumentException(PASSWORD + ENCODED.hash()));
        assertThatThrownBy(() -> new PasswordService(hasher, CLOCK).matches(PASSWORD, credential()))
                .isInstanceOf(InvalidStoredCredentialException.class)
                .hasMessage("Invalid stored password credential")
                .hasNoCause();
    }

    @Test
    void normalizeNewPasswordBeforeHashing() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        when(hasher.encode("é".repeat(15))).thenReturn(ENCODED);

        assertThat(new PasswordService(hasher, CLOCK).encodeNewPassword("e\u0301".repeat(15)))
                .isSameAs(ENCODED);
        verify(hasher).encode("é".repeat(15));
        verifyNoMoreInteractions(hasher);
    }

    @Test
    void rejectMissingEncodedValueFromHasher() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        assertThatThrownBy(() -> new PasswordService(hasher, CLOCK).encodeNewPassword(PASSWORD))
                .isInstanceOf(InvalidStoredCredentialException.class)
                .hasMessage("Invalid stored password credential")
                .hasNoCause();
    }

    @Test
    void sanitizeHashCreationErrorsWithoutRetainingSecretCause() {
        PasswordHasher hasher = mock(PasswordHasher.class);
        when(hasher.encode(PASSWORD)).thenThrow(new IllegalArgumentException(PASSWORD));
        assertThatThrownBy(() -> new PasswordService(hasher, CLOCK).encodeNewPassword(PASSWORD))
                .isInstanceOf(InvalidStoredCredentialException.class)
                .hasMessage("Invalid stored password credential")
                .hasNoCause();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "plaintext secret", "$2a$12$invalid", "{noop}password"})
    void encodedValueCannotWrapRawOrMalformedPasswords(String value) {
        assertThatThrownBy(() -> EncodedPassword.bcrypt(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid encoded password")
                .hasNoCause();
    }

    @Test
    void requireFactoryArguments() {
        assertThatThrownBy(() -> PasswordCredential.create(null, ENCODED, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> PasswordCredential.create(account(AccountProvider.LOCAL), null, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> PasswordCredential.create(account(AccountProvider.LOCAL), ENCODED, null))
                .isInstanceOf(NullPointerException.class);
    }
}
