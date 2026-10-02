package com.tutornet.identity.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AccountIdentifierTests {
    private final Account account = new Account(new User(UserStatus.ACTIVE), AccountProvider.LOCAL, null);

    @Test
    void createEmailWithConsistentValuesAndNoVerification() {
        var identifier = AccountIdentifier.email(account, "  Huan@Gmail.com ");
        assertThat(identifier.getAccount()).isSameAs(account);
        assertThat(identifier.getIdentifierType()).isEqualTo(IdentifierType.EMAIL);
        assertThat(identifier.getIdentifierValue()).isEqualTo("Huan@Gmail.com");
        assertThat(identifier.getIdentifierNormalized()).isEqualTo("huan@gmail.com");
        assertThat(identifier.getVerifiedAt()).isNull();
    }

    @Test
    void rejectInvalidEmailAndMissingAccount() {
        assertThatThrownBy(() -> AccountIdentifier.email(account, "bad"))
                .isInstanceOf(InvalidEmailIdentifierException.class);
        assertThatThrownBy(() -> AccountIdentifier.email(null, "u@example.com"))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("account");
    }

    @Test
    void rejectEmailThroughOldConstructorEvenWithCorrectNormalization() {
        for (String normalized : new String[] {"a@example.com", "b@example.com"}) {
            assertThatThrownBy(() -> new AccountIdentifier(account, IdentifierType.EMAIL, "A@example.com", normalized))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Use AccountIdentifier.email(account, rawEmail)");
        }
    }

    @ParameterizedTest
    @EnumSource(
            value = IdentifierType.class,
            names = {"PHONE", "USERNAME"})
    void preserveNonEmailConstructorBehavior(IdentifierType type) {
        var identifier = new AccountIdentifier(account, type, "Original", "supplied-normalized");
        assertThat(identifier.getIdentifierType()).isEqualTo(type);
        assertThat(identifier.getIdentifierValue()).isEqualTo("Original");
        assertThat(identifier.getIdentifierNormalized()).isEqualTo("supplied-normalized");
    }
}
