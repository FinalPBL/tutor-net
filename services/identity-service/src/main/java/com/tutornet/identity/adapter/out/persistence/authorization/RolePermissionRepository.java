package com.tutornet.identity.adapter.out.persistence.authorization;

import com.tutornet.identity.authorization.domain.RolePermission;
import com.tutornet.identity.authorization.domain.RolePermissionId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolePermissionRepository extends JpaRepository<RolePermission, RolePermissionId> {

    List<RolePermission> findAllByRole_Id(UUID roleId);

    List<RolePermission> findAllByPermission_Id(UUID permissionId);
}
