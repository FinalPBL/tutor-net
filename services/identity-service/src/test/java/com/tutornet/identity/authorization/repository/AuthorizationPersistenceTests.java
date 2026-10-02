package com.tutornet.identity.authorization.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.identity.adapter.out.persistence.authorization.PermissionRepository;
import com.tutornet.identity.adapter.out.persistence.authorization.RolePermissionRepository;
import com.tutornet.identity.adapter.out.persistence.authorization.RoleRepository;
import com.tutornet.identity.adapter.out.persistence.authorization.UserRoleRepository;
import com.tutornet.identity.adapter.out.persistence.identity.UserRepository;
import com.tutornet.identity.authorization.domain.Permission;
import com.tutornet.identity.authorization.domain.Role;
import com.tutornet.identity.authorization.domain.RolePermission;
import com.tutornet.identity.authorization.domain.RolePermissionId;
import com.tutornet.identity.authorization.domain.UserRole;
import com.tutornet.identity.authorization.domain.UserRoleId;
import com.tutornet.identity.identity.domain.User;
import com.tutornet.identity.identity.domain.UserStatus;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(showSql = false)
@org.springframework.context.annotation.Import(
        com.tutornet.identity.platform.configuration.CapabilityJpaConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("persistence-test")
@EnabledIfEnvironmentVariable(named = "IDENTITY_TEST_DATABASE_URL", matches = ".+")
class AuthorizationPersistenceTests {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void loadDefaultRolesSeededByFlyway() {
        assertThat(roleRepository.findAll())
                .extracting(Role::getCode)
                .containsExactlyInAnyOrder("ADMIN", "TUTOR", "LEARNER");
        assertThat(roleRepository.findByCode("TUTOR").orElseThrow().getName()).isEqualTo("Tutor");
        assertThat(permissionRepository.count()).isZero();
        assertThat(userRepository.count()).isZero();
    }

    @Test
    void persistRoleWithGeneratedIdAndTimestamps() {
        String description = "Role description ".repeat(30);
        Role role = roleRepository.saveAndFlush(new Role("AUDITOR", "Audit reviewer", description));
        entityManager.clear();

        Role restoredRole = roleRepository.findByCode("AUDITOR").orElseThrow();
        assertThat(restoredRole.getId()).isEqualTo(role.getId()).isNotNull();
        assertThat(restoredRole.getName()).isEqualTo("Audit reviewer");
        assertThat(restoredRole.getDescription()).isEqualTo(description);
        assertThat(restoredRole.getCreatedAt()).isNotNull();
        assertThat(restoredRole.getUpdatedAt()).isNotNull();
    }

    @Test
    void rejectDuplicateRoleCodeRegardlessOfDisplayName() {
        assertThatThrownBy(() -> roleRepository.saveAndFlush(new Role("TUTOR", "Another name", null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_roles_code");
    }

    @Test
    void persistPermissionUsingResourceActionCode() {
        String description = "Permission description ".repeat(30);
        Permission permission = permissionRepository.saveAndFlush(new Permission("role", "read", description));
        entityManager.clear();

        Permission restoredPermission =
                permissionRepository.findByCode("role:read").orElseThrow();
        assertThat(restoredPermission.getId()).isEqualTo(permission.getId()).isNotNull();
        assertThat(restoredPermission.getResource()).isEqualTo("role");
        assertThat(restoredPermission.getAction()).isEqualTo("read");
        assertThat(restoredPermission.getDescription()).isEqualTo(description);
        assertThat(restoredPermission.getCreatedAt()).isNotNull();
    }

    @Test
    void rejectDuplicatePermissionCodeIndependentlyOfResourceAction() {
        permissionRepository.saveAndFlush(new Permission("role", "read", null));

        // SQL isolates this UNIQUE constraint from the independent resource/action constraint.
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO permissions (id, code, resource, action, created_at)
                VALUES (gen_random_uuid(), 'role:read', 'permission', 'read', CURRENT_TIMESTAMP)
                """))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_permissions_code");
    }

    @Test
    void rejectDuplicateResourceActionIndependentlyOfPermissionCode() {
        permissionRepository.saveAndFlush(new Permission("role", "read", null));

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO permissions (id, code, resource, action, created_at)
                VALUES (gen_random_uuid(), 'another:code', 'role', 'read', CURRENT_TIMESTAMP)
                """))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("uq_permissions_resource_action");
    }

    @Test
    void persistUserRoleAndReloadCompositeKeyRelationships() {
        User user = persistUser();
        Role role = findTutorRole();
        UserRole assignment = new UserRole(user, role);
        assertThat(assignment.isNew()).isTrue();
        userRoleRepository.saveAndFlush(assignment);
        assertThat(assignment.isNew()).isFalse();
        entityManager.clear();

        UserRole restoredAssignment = userRoleRepository
                .findById(new UserRoleId(user.getId(), role.getId()))
                .orElseThrow();
        assertThat(restoredAssignment.getUser().getId()).isEqualTo(user.getId());
        assertThat(restoredAssignment.getRole().getCode()).isEqualTo("TUTOR");
        assertThat(restoredAssignment.getAssignedAt()).isNotNull().isBeforeOrEqualTo(Instant.now());
        assertThat(restoredAssignment.isNew()).isFalse();
        Instant assignedAt = restoredAssignment.getAssignedAt();
        userRoleRepository.saveAndFlush(restoredAssignment);
        assertThat(restoredAssignment.getAssignedAt()).isEqualTo(assignedAt);
        assertThat(userRoleRepository.findAllByUser_Id(user.getId())).hasSize(1);
    }

    @Test
    void rejectDuplicateUserRoleThroughRepositorySave() {
        User user = persistUser();
        Role role = findTutorRole();
        userRoleRepository.saveAndFlush(new UserRole(user, role));
        entityManager.clear();

        UserRole duplicateAssignment = new UserRole(
                userRepository.getReferenceById(user.getId()), roleRepository.getReferenceById(role.getId()));
        assertThatThrownBy(() -> userRoleRepository.saveAndFlush(duplicateAssignment))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("pk_user_roles");
    }

    @Test
    void persistRolePermissionAndReloadCompositeKeyRelationships() {
        Role role = findTutorRole();
        Permission permission = persistReadPermission();
        RolePermission grant = new RolePermission(role, permission);
        assertThat(grant.isNew()).isTrue();
        rolePermissionRepository.saveAndFlush(grant);
        assertThat(grant.isNew()).isFalse();
        entityManager.clear();

        RolePermission restoredGrant = rolePermissionRepository
                .findById(new RolePermissionId(role.getId(), permission.getId()))
                .orElseThrow();
        assertThat(restoredGrant.getRole().getCode()).isEqualTo("TUTOR");
        assertThat(restoredGrant.getPermission().getCode()).isEqualTo("role:read");
        assertThat(restoredGrant.isNew()).isFalse();
        rolePermissionRepository.saveAndFlush(restoredGrant);
        assertThat(rolePermissionRepository.findAllByRole_Id(role.getId())).hasSize(1);
    }

    @Test
    void rejectDuplicateRolePermissionThroughRepositorySave() {
        Role role = findTutorRole();
        Permission permission = persistReadPermission();
        rolePermissionRepository.saveAndFlush(new RolePermission(role, permission));
        entityManager.clear();

        RolePermission duplicateGrant = new RolePermission(
                roleRepository.getReferenceById(role.getId()),
                permissionRepository.getReferenceById(permission.getId()));
        assertThatThrownBy(() -> rolePermissionRepository.saveAndFlush(duplicateGrant))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("pk_role_permissions");
    }

    @Test
    void persistMultipleRolesForOneUser() {
        User user = persistUser();
        Role tutorRole = findTutorRole();
        Role learnerRole = roleRepository.findByCode("LEARNER").orElseThrow();
        userRoleRepository.saveAndFlush(new UserRole(user, tutorRole));
        userRoleRepository.saveAndFlush(new UserRole(user, learnerRole));
        entityManager.clear();

        assertThat(userRoleRepository.findAllByUser_Id(user.getId()))
                .extracting(assignment -> assignment.getRole().getCode())
                .containsExactlyInAnyOrder("TUTOR", "LEARNER");
    }

    @Test
    void persistMultiplePermissionsForOneRole() {
        Role role = findTutorRole();
        Permission readPermission = persistReadPermission();
        Permission createPermission = permissionRepository.saveAndFlush(new Permission("role", "create", null));
        rolePermissionRepository.saveAndFlush(new RolePermission(role, readPermission));
        rolePermissionRepository.saveAndFlush(new RolePermission(role, createPermission));
        entityManager.clear();

        assertThat(rolePermissionRepository.findAllByRole_Id(role.getId()))
                .extracting(grant -> grant.getPermission().getCode())
                .containsExactlyInAnyOrder("role:read", "role:create");
    }

    @Test
    void persistOnePermissionForMultipleRoles() {
        Permission permission = persistReadPermission();
        Role tutorRole = findTutorRole();
        Role learnerRole = roleRepository.findByCode("LEARNER").orElseThrow();
        rolePermissionRepository.saveAndFlush(new RolePermission(tutorRole, permission));
        rolePermissionRepository.saveAndFlush(new RolePermission(learnerRole, permission));
        entityManager.clear();

        assertThat(rolePermissionRepository.findAllByPermission_Id(permission.getId()))
                .extracting(grant -> grant.getRole().getCode())
                .containsExactlyInAnyOrder("TUTOR", "LEARNER");
    }

    @Test
    void rejectDeletingUserWithRole() {
        User user = persistUser();
        Role role = findTutorRole();
        userRoleRepository.saveAndFlush(new UserRole(user, role));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM users WHERE id = ?", user.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_user_roles_user");
    }

    @Test
    void rejectDeletingRoleWithUser() {
        Role role = findTutorRole();
        userRoleRepository.saveAndFlush(new UserRole(persistUser(), role));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM roles WHERE id = ?", role.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_user_roles_role");
    }

    @Test
    void rejectDeletingRoleWithPermission() {
        Role role = findTutorRole();
        rolePermissionRepository.saveAndFlush(new RolePermission(role, persistReadPermission()));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM roles WHERE id = ?", role.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_role_permissions_role");
    }

    @Test
    void rejectDeletingPermissionWithRole() {
        Permission permission = persistReadPermission();
        rolePermissionRepository.saveAndFlush(new RolePermission(findTutorRole(), permission));

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM permissions WHERE id = ?", permission.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_role_permissions_permission");
    }

    @Test
    void deleteLinksWithoutDeletingParents() {
        User user = persistUser();
        Role role = findTutorRole();
        Permission permission = persistReadPermission();
        UserRole assignment = userRoleRepository.saveAndFlush(new UserRole(user, role));
        RolePermission grant = rolePermissionRepository.saveAndFlush(new RolePermission(role, permission));

        userRoleRepository.delete(assignment);
        userRoleRepository.flush();
        rolePermissionRepository.delete(grant);
        rolePermissionRepository.flush();
        entityManager.clear();

        assertThat(userRoleRepository.existsById(assignment.getId())).isFalse();
        assertThat(rolePermissionRepository.existsById(grant.getId())).isFalse();
        assertThat(userRepository.existsById(user.getId())).isTrue();
        assertThat(roleRepository.existsById(role.getId())).isTrue();
        assertThat(permissionRepository.existsById(permission.getId())).isTrue();
    }

    private User persistUser() {
        return userRepository.saveAndFlush(new User(UserStatus.ACTIVE));
    }

    private Role findTutorRole() {
        return roleRepository.findByCode("TUTOR").orElseThrow();
    }

    private Permission persistReadPermission() {
        return permissionRepository.saveAndFlush(new Permission("role", "read", null));
    }
}
