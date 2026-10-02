package com.tutornet.identity.application.port.in;

import com.tutornet.identity.identity.domain.AccountIdentifier;
import java.util.Optional;

public interface FindEmailIdentifier {
    Optional<AccountIdentifier> findByEmail(String rawEmail);
}
