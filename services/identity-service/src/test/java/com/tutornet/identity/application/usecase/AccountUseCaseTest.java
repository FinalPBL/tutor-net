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
}
