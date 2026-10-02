package com.tutornet.identity.identity.application;

import com.tutornet.identity.application.port.in.FindEmailIdentifier;
import com.tutornet.identity.application.port.out.AccountIdentifierReader;
import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.EmailIdentifierNormalizer;
import java.util.Objects;
import java.util.Optional;

public class EmailIdentifierLookup implements FindEmailIdentifier {

    private final AccountIdentifierReader repository;

    public EmailIdentifierLookup(AccountIdentifierReader repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    @Override
    public Optional<AccountIdentifier> findByEmail(String rawEmail) {
        var email = EmailIdentifierNormalizer.normalize(rawEmail);
        return repository.findByNormalizedEmail(email.normalized());
    }
}
