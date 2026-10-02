package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.IdentifierType;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class AccountIdentifierPersistenceAdapter implements AccountIdentifierReader {
    private final AccountIdentifierRepository repository;

    public AccountIdentifierPersistenceAdapter(AccountIdentifierRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public Optional<AccountIdentifier> findByNormalizedEmail(String normalizedEmail) {
        return repository.findByIdentifierTypeAndIdentifierNormalized(IdentifierType.EMAIL, normalizedEmail);
    }
}
