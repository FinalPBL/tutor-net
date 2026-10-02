package com.tutornet.identity.authorization.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorizationIdTests {

    @Test
    void compareUserRoleIdsByBothKeyFields() {
        UUID userId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UserRoleId assignmentId = new UserRoleId(userId, roleId);
        UserRoleId equivalentId = new UserRoleId(userId, roleId);

        assertThat(assignmentId).isEqualTo(equivalentId).hasSameHashCodeAs(equivalentId);
        assertThat(assignmentId).isNotEqualTo(new UserRoleId(UUID.randomUUID(), roleId));
        assertThat(assignmentId).isNotEqualTo(new UserRoleId(userId, UUID.randomUUID()));
        assertThat(assignmentId).isNotEqualTo(null).isNotEqualTo(new RolePermissionId(userId, roleId));
        assertThat(Set.of(assignmentId)).contains(equivalentId);
    }

    @Test
    void compareRolePermissionIdsByBothKeyFields() {
        UUID roleId = UUID.randomUUID();
        UUID permissionId = UUID.randomUUID();
        RolePermissionId grantId = new RolePermissionId(roleId, permissionId);
        RolePermissionId equivalentId = new RolePermissionId(roleId, permissionId);

        assertThat(grantId).isEqualTo(equivalentId).hasSameHashCodeAs(equivalentId);
        assertThat(grantId).isNotEqualTo(new RolePermissionId(UUID.randomUUID(), permissionId));
        assertThat(grantId).isNotEqualTo(new RolePermissionId(roleId, UUID.randomUUID()));
        assertThat(grantId).isNotEqualTo(null).isNotEqualTo(new UserRoleId(roleId, permissionId));
        assertThat(Set.of(grantId)).contains(equivalentId);
    }
}
