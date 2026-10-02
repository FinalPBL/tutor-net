package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.identity.domain.Account;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findAllByUser_Id(UUID userId);
}
