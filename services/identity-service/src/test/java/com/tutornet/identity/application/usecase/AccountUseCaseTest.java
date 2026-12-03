package com.tutornet.identity.application.usecase;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.port.in.AccountOperations.*;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.IdentityAccount;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class AccountUseCaseTest {
    final IdentityStore identity = mock(IdentityStore.class);
    final AccountStore store = mock(AccountStore.class);
    final Clock clock = Clock.fixed(Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC);
    final Caller caller = new Caller(UUID.randomUUID(), UUID.randomUUID(), 1);
    final AccountUseCase use = new AccountUseCase(identity, store, mock(PasswordHasher.class), clock);

    IdentityAccount actor(String role) {
        var actor = new IdentityAccount(
                caller.userId(), UUID.randomUUID(), "a@example.test", "hash", true, "ACTIVE", 1, List.of(role));
        when(identity.findUser(caller.userId())).thenReturn(Optional.of(actor));
        when(identity.lockUser(caller.userId())).thenReturn(Optional.of(actor));
        when(identity.sessionActive(caller.userId(), caller.sessionId(), 1, clock.instant()))
                .thenReturn(true);
        return actor;
    }

    @Test
    void readAuthorizationDoesNotLockButStillRejectsMissingPermissionAndRevokedSession() {
        actor("TUTOR");
        assertThatThrownBy(() -> use.users(caller, null, 0, 20)).isInstanceOf(AccountFailure.class);
        when(store.hasPermission(caller.userId(), "identity.users.read")).thenReturn(true);
        use.users(caller, null, 0, 20);
        verify(identity, never()).lockUser(any());
        verify(store, never()).lockAdministration();
        when(identity.sessionActive(caller.userId(), caller.sessionId(), 1, clock.instant()))
                .thenReturn(false);
        assertThatThrownBy(() -> use.users(caller, null, 0, 20)).isInstanceOf(AccountFailure.class);
    }

    @Test
    void permissionChangesKeepSessionsAndSerializeAdministrators() {
        actor("ADMIN");
        when(store.roles()).thenReturn(List.of(new RoleView("TUTOR", "Tutor")));
        when(store.permissions()).thenReturn(List.of(new PermissionView("identity.users.read", "users", "read", "")));
        use.assignPermission(caller, "TUTOR", "identity.users.read", true, "delegate");
        var order = inOrder(store, identity);
        order.verify(store).lockAdministration();
        order.verify(identity).lockUser(caller.userId());
        verify(store).setPermission("TUTOR", "identity.users.read", true, clock.instant());
        verify(store, never()).invalidate(any(), any());
    }

    @Test
    void lastAdminCannotBeLockedAndDelegatedOperatorCannotMutateAdmin() {
        var admin = actor("ADMIN");
        when(store.user(caller.userId()))
                .thenReturn(Optional.of(
                        new UserDetails(caller.userId(), admin.email(), "ACTIVE", true, List.of("ADMIN"), 1)));
        when(store.activeAdmins()).thenReturn(1L);
        assertThatThrownBy(() -> use.setLocked(caller, caller.userId(), true, "lock"))
                .isInstanceOf(AccountFailure.class);
        actor("TUTOR");
        when(store.hasPermission(caller.userId(), "identity.users.status")).thenReturn(true);
        assertThatThrownBy(() -> use.setDisabled(caller, caller.userId(), true, "disable"))
                .isInstanceOf(AccountFailure.class);
        verify(store, never()).setStatus(any(), any(), any());
    }

    UUID tutorCandidate(List<String> roles) {
        UUID id = UUID.randomUUID();
        when(identity.lockUser(id))
                .thenReturn(Optional.of(new IdentityAccount(
                        id, UUID.randomUUID(), "t@example.test", "hash", true, "ACTIVE", 1, roles)));
        when(store.user(id)).thenReturn(Optional.of(new UserDetails(id, "t@example.test", "ACTIVE", true, roles, 1)));
        return id;
    }

    UUID roleTarget(List<String> roles) {
        UUID id = UUID.randomUUID();
        when(identity.lockUser(id))
                .thenReturn(Optional.of(new IdentityAccount(
                        id, UUID.randomUUID(), "u@example.test", "hash", true, "ACTIVE", 1, roles)));
        when(store.user(id)).thenReturn(Optional.of(new UserDetails(id, "u@example.test", "ACTIVE", true, roles, 1)));
        when(store.roles())
                .thenReturn(List.of(
                        new RoleView("ADMIN", "Administrator"),
                        new RoleView("TUTOR", "Tutor"),
                        new RoleView("LEARNER", "Learner")));
        return id;
    }

    @Test
    void adminGrantingTutorKeepsEverySessionButMovesTheAccessContextVersion() {
        actor("ADMIN");
        UUID id = roleTarget(List.of("LEARNER"));
        use.assignRole(caller, id, "TUTOR", true, "approved application");
        var order = inOrder(store);
        order.verify(store).setRole(id, "TUTOR", true, clock.instant());
        order.verify(store).bumpVersion(id, clock.instant());
        verify(store, never()).invalidate(any(), any());
        verify(store).audit(caller.userId(), id, "ROLE_GRANTED:TUTOR", "approved application", clock.instant());
    }

    @Test
    void adminRevokingTutorRevokesEverySession() {
        actor("ADMIN");
        UUID id = roleTarget(List.of("LEARNER", "TUTOR"));
        use.assignRole(caller, id, "TUTOR", false, "assignment withdrawn");
        verify(store).setRole(id, "TUTOR", false, clock.instant());
        verify(store).invalidate(id, clock.instant());
        verify(store, never()).bumpVersion(any(), any());
    }

    @Test
    void grantingAdministratorStillForcesAFreshLogin() {
        actor("ADMIN");
        UUID id = roleTarget(List.of("LEARNER"));
        use.assignRole(caller, id, "ADMIN", true, "second administrator");
        verify(store).setRole(id, "ADMIN", true, clock.instant());
        verify(store).invalidate(id, clock.instant());
        verify(store, never()).bumpVersion(any(), any());
    }

    @Test
    void grantingARoleTheUserAlreadyHasChangesNothing() {
        actor("ADMIN");
        UUID id = roleTarget(List.of("LEARNER", "TUTOR"));
        use.assignRole(caller, id, "TUTOR", true, "again");
        verify(store, never()).setRole(any(), any(), anyBoolean(), any());
        verify(store, never()).bumpVersion(any(), any());
        verify(store, never()).invalidate(any(), any());
    }

    @Test
    void verifiedTutorGetsTheRoleWithoutLosingSessions() {
        UUID id = tutorCandidate(List.of("LEARNER"));
        UUID admin = UUID.randomUUID();
        when(store.user(admin))
                .thenReturn(Optional.of(new UserDetails(admin, "a@example.test", "ACTIVE", true, List.of("ADMIN"), 1)));
        assertThat(use.applyTutorVerification(id, true, admin)).isEqualTo(TutorRoleChange.GRANTED);
        var order = inOrder(identity, store);
        order.verify(identity).lockUser(id);
        order.verify(store).setRole(id, "TUTOR", true, clock.instant());
        // Sessions survive, but the access-context version must move so Profile sees the new roles.
        order.verify(store).bumpVersion(id, clock.instant());
        verify(store, never()).invalidate(any(), any());
        verify(store)
                .audit(
                        admin,
                        id,
                        "ROLE_GRANTED:TUTOR",
                        "PROFILE_TUTOR_VERIFICATION decidedBy=" + admin,
                        clock.instant());
    }

    @Test
    void rejectedTutorLosesTheRoleAndEverySession() {
        UUID id = tutorCandidate(List.of("LEARNER", "TUTOR"));
        UUID unknownAdmin = UUID.randomUUID();
        when(store.user(unknownAdmin)).thenReturn(Optional.empty());
        assertThat(use.applyTutorVerification(id, false, unknownAdmin)).isEqualTo(TutorRoleChange.REVOKED);
        verify(store).setRole(id, "TUTOR", false, clock.instant());
        verify(store).invalidate(id, clock.instant());
        verify(store, never()).bumpVersion(any(), any());
        // The audit actor must reference an Identity user, so an unknown admin is attributed to the target.
        verify(store).audit(eq(id), eq(id), eq("ROLE_REVOKED:TUTOR"), any(), eq(clock.instant()));
    }

    @Test
    void repeatedOrIrrelevantDecisionsChangeNothing() {
        UUID tutor = tutorCandidate(List.of("LEARNER", "TUTOR"));
        assertThat(use.applyTutorVerification(tutor, true, UUID.randomUUID())).isEqualTo(TutorRoleChange.UNCHANGED);
        UUID learner = tutorCandidate(List.of("LEARNER"));
        assertThat(use.applyTutorVerification(learner, false, UUID.randomUUID()))
                .isEqualTo(TutorRoleChange.UNCHANGED);
        UUID missing = UUID.randomUUID();
        when(identity.lockUser(missing)).thenReturn(Optional.empty());
        assertThat(use.applyTutorVerification(missing, true, UUID.randomUUID()))
                .isEqualTo(TutorRoleChange.UNKNOWN_USER);
        verify(store, never()).setRole(any(), any(), anyBoolean(), any());
        verify(store, never()).invalidate(any(), any());
        verify(store, never()).audit(any(), any(), any(), any(), any());
    }
}
