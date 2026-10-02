package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.identity.domain.AccountIdentifier;
import com.tutornet.identity.identity.domain.IdentifierType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountIdentifierRepository extends JpaRepository<AccountIdentifier, UUID> {

    List<AccountIdentifier> findAllByAccount_Id(UUID accountId);

    Optional<AccountIdentifier> findByIdentifierTypeAndIdentifierNormalized(
            IdentifierType identifierType, String identifierNormalized);
}
