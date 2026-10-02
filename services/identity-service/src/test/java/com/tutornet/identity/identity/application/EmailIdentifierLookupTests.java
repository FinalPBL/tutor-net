package com.tutornet.identity.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.identity.domain.Account;
import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.AccountProvider;
import com.tutornet.identity.identity.domain.InvalidEmailIdentifierException;
import com.tutornet.identity.identity.domain.User;
import com.tutornet.identity.identity.domain.UserStatus;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailIdentifierLookupTests {
    private final AccountIdentifierReader repository = mock(AccountIdentifierReader.class);
    private final EmailIdentifierLookup lookup = new EmailIdentifierLookup(repository);

    @Test
    void normalizeBeforeQueryAndReturnSameRepositoryResult() {
        var account = new Account(new User(UserStatus.ACTIVE), AccountProvider.LOCAL, null);
        var expected = Optional.of(AccountIdentifier.email(account, "Hu.An+Tag@Gmail.com"));
        when(repository.findByNormalizedEmail("hu.an+tag@gmail.com")).thenReturn(expected);
        assertThat(lookup.findByEmail("  Hu.An+Tag@Gmail.com\t")).isSameAs(expected);
        verify(repository).findByNormalizedEmail("hu.an+tag@gmail.com");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void preserveEmptyResult() {
        when(repository.findByNormalizedEmail("u@example.com")).thenReturn(Optional.empty());
        assertThat(lookup.findByEmail("U@example.com")).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "bad", "u@@example.com"})
    void rejectInvalidInputBeforeRepository(String input) {
        assertThatThrownBy(() -> lookup.findByEmail(input)).isInstanceOf(InvalidEmailIdentifierException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectOverlongInputBeforeRepository() {
        assertThatThrownBy(() -> lookup.findByEmail("a".repeat(65) + "@example.com"))
                .isInstanceOf(InvalidEmailIdentifierException.class);
        verifyNoInteractions(repository);
    }
}
