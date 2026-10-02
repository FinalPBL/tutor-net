package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.application.port.out.LocalLoginCredentials;
import com.tutornet.identity.identity.domain.Account;
import com.tutornet.identity.identity.domain.AccountProvider;
import com.tutornet.identity.identity.domain.IdentifierType;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class LocalLoginCredentialsAdapter implements LocalLoginCredentials {
    private final AccountIdentifierRepository identifiers;
    private final PasswordCredentialRepository credentials;

    public LocalLoginCredentialsAdapter(
            AccountIdentifierRepository identifiers, PasswordCredentialRepository credentials) {
        this.identifiers = Objects.requireNonNull(identifiers, "identifiers");
        this.credentials = Objects.requireNonNull(credentials, "credentials");
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Candidate> findByNormalizedEmail(String normalizedEmail) {
        return identifiers
                .findByIdentifierTypeAndIdentifierNormalized(IdentifierType.EMAIL, normalizedEmail)
                .filter(identifier -> identifier.getAccount().getProvider() == AccountProvider.LOCAL)
                .flatMap(identifier -> {
                    Account account = identifier.getAccount();
                    return credentials
                            .findByAccountId(account.getId())
                            .map(credential -> new Candidate(
                                    account.getUser().getId(),
                                    account.getId(),
                                    account.getUser().getStatus(),
                                    identifier.getVerifiedAt() != null,
                                    credential));
                });
    }
}
