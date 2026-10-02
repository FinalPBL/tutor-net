package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.identity.domain.PasswordCredential;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasswordCredentialRepository extends JpaRepository<PasswordCredential, UUID> {
    @EntityGraph(attributePaths = "account")
    Optional<PasswordCredential> findByAccountId(UUID accountId);
}
