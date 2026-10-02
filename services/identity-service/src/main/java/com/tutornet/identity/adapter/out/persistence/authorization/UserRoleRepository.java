package com.tutornet.identity.adapter.out.persistence.authorization;

import com.tutornet.identity.authorization.domain.UserRole;
import com.tutornet.identity.authorization.domain.UserRoleId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {

    List<UserRole> findAllByUser_Id(UUID userId);
}
