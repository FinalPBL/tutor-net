package com.tutornet.identity.application.usecase;

import static com.tutornet.identity.application.usecase.AccountFailure.Code.*;

import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.*;
import java.time.Clock;
import java.util.*;

public final class AccountUseCase implements AccountOperations {
    private final IdentityStore identity;
    private final AccountStore store;
    private final PasswordHasher passwords;
    private final Clock clock;

    public AccountUseCase(IdentityStore identity, AccountStore store, PasswordHasher passwords, Clock clock) {
        this.identity = identity;
        this.store = store;
        this.passwords = passwords;
        this.clock = clock;
    }

    private IdentityAccount caller(Caller c) {
        IdentityAccount a = identity.lockUser(c.userId()).orElseThrow(() -> new AccountFailure(FORBIDDEN));
        if (!a.active()
                || !a.verified()
                || !identity.sessionActive(c.userId(), c.sessionId(), c.authVersion(), clock.instant()))
            throw new AccountFailure(FORBIDDEN);
        return a;
    }

    private void admin(Caller c) {
        // One service-owned lock serializes administrator changes, including the last-admin invariant.
        // Acquire it before user locks on every admin path to preserve a consistent lock order.
        store.lockAdministration();
        if (!caller(c).roles().contains("ADMIN")) throw new AccountFailure(FORBIDDEN);
    }

    private UserDetails target(UUID id) {
        identity.lockUser(id).orElseThrow(() -> new AccountFailure(NOT_FOUND));
        return store.user(id).orElseThrow(() -> new AccountFailure(NOT_FOUND));
    }

    private String reason(String r) {
        if (r == null || r.isBlank() || r.length() > 500) throw new AccountFailure(INVALID_INPUT);
        return r.strip();
    }

    public void changePassword(Caller c, String current, String next) {
        IdentityAccount a = caller(c);
        if (!passwords.matches(PasswordPolicy.prepareVerificationCandidate(current), a.passwordHash()))
            throw new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED);
        identity.resetPassword(c.userId(), passwords.encode(PasswordPolicy.validateNewPassword(next)), clock.instant());
        store.audit(c.userId(), c.userId(), "PASSWORD_CHANGED", null, clock.instant());
    }

    public List<SessionView> sessions(Caller c) {
        caller(c);
        return store.sessions(c.userId(), c.sessionId(), clock.instant());
    }

    public void revokeSession(Caller c, UUID session) {
        caller(c);
        if (!store.ownsSession(c.userId(), session)) throw new AccountFailure(NOT_FOUND);
        identity.revokeFamily(session);
        store.audit(c.userId(), c.userId(), "SESSION_REVOKED", null, clock.instant());
    }

    public void revokeAll(Caller c) {
        caller(c);
        store.revokeAll(c.userId());
        store.audit(c.userId(), c.userId(), "ALL_SESSIONS_REVOKED", null, clock.instant());
    }

    public UserPage users(Caller c, String email, int page, int size) {
        admin(c);
        if (page < 0 || size < 1 || size > 100 || page > 1000000) throw new AccountFailure(INVALID_INPUT);
        return store.users(
                email == null
                        ? null
                        : EmailIdentifierNormalizer.normalize(email).normalized(),
                page,
                size);
    }

    public UserDetails user(Caller c, UUID id) {
        admin(c);
        return target(id);
    }

    public void setLocked(Caller c, UUID id, boolean locked, String why) {
        why = reason(why);
        admin(c);
        UserDetails u = target(id);
        if (u.status().equals("DISABLED")) throw new AccountFailure(STATE_CONFLICT);
        String status = locked ? "LOCKED" : "ACTIVE";
        if (u.status().equals(status)) return;
        if (locked && u.roles().contains("ADMIN") && u.emailVerified() && store.activeAdmins() <= 1)
            throw new AccountFailure(LAST_ADMIN);
        store.setStatus(id, status, clock.instant());
        store.invalidate(id, clock.instant());
        store.audit(c.userId(), id, locked ? "USER_LOCKED" : "USER_UNLOCKED", why, clock.instant());
    }

    public void revokeUserSessions(Caller c, UUID id, String why) {
        why = reason(why);
        admin(c);
        target(id);
        store.revokeAll(id);
        store.audit(c.userId(), id, "ADMIN_SESSIONS_REVOKED", why, clock.instant());
    }

    public List<RoleView> roles(Caller c) {
        admin(c);
        return store.roles();
    }

    public List<String> userRoles(Caller c, UUID id) {
        return user(c, id).roles();
    }

    public void assignRole(Caller c, UUID id, String role, boolean assigned, String why) {
        why = reason(why);
        admin(c);
        UserDetails u = target(id);
        if (store.roles().stream().noneMatch(r -> r.code().equals(role))) throw new AccountFailure(NOT_FOUND);
        if (u.roles().contains(role) == assigned) return;
        if (role.equals("ADMIN")
                && !assigned
                && u.status().equals("ACTIVE")
                && u.emailVerified()
                && store.activeAdmins() <= 1) throw new AccountFailure(LAST_ADMIN);
        store.setRole(id, role, assigned, clock.instant());
        store.invalidate(id, clock.instant());
        store.audit(c.userId(), id, (assigned ? "ROLE_GRANTED:" : "ROLE_REVOKED:") + role, why, clock.instant());
    }

    public AccessContext accessContext(UUID id) {
        UserDetails u = target(id);
        return new AccessContext(id, u.roles(), u.status().equals("ACTIVE") && u.emailVerified(), u.version());
    }
}
