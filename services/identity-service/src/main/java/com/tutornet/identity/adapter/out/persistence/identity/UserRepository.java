package com.tutornet.identity.adapter.out.persistence.identity;

import com.tutornet.identity.identity.domain.User;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {}
