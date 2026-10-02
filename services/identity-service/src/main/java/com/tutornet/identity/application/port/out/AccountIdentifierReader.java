package com.tutornet.identity.application.port.out;

import com.tutornet.identity.identity.domain.AccountIdentifier;
import java.util.Optional;

/** Reads email identifiers after the application has normalized and validated input. */
public interface AccountIdentifierReader {
    Optional<AccountIdentifier> findByNormalizedEmail(String normalizedEmail);
}
