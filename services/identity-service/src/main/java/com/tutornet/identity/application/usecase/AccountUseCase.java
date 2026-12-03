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
    private final PasswordProofThrottle proofs;

    public AccountUseCase(IdentityStore identity, AccountStore store, PasswordHasher passwords, Clock clock) {
        this(identity, store, passwords, clock, new PasswordProofThrottle(clock));
    }

    public AccountUseCase(
            IdentityStore identity,
            AccountStore store,
            PasswordHasher passwords,
            Clock clock,
            PasswordProofThrottle proofs) {
        this.identity = identity;
        this.store = store;
        this.passwords = passwords;
        this.clock = clock;
        this.proofs = proofs;
    }

    private IdentityAccount caller(Caller c) {
        return caller(c, true);
    }

    private IdentityAccount caller(Caller c, boolean lock) {
        IdentityAccount a = (lock ? identity.lockUser(c.userId()) : identity.findUser(c.userId()))
                .orElseThrow(() -> new AccountFailure(FORBIDDEN));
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

    private IdentityAccount authorize(Caller c, String permission) {
        store.lockAdministration();
        IdentityAccount a = caller(c);
        if (!a.roles().contains("ADMIN") && !store.hasPermission(c.userId(), permission))
            throw new AccountFailure(FORBIDDEN);
        return a;
    }

    private void readAdmin(Caller c) {
        if (!caller(c, false).roles().contains("ADMIN")) throw new AccountFailure(FORBIDDEN);
    }

    private void readAuthorize(Caller c, String permission) {
        if (!caller(c, false).roles().contains("ADMIN") && !store.hasPermission(c.userId(), permission))
            throw new AccountFailure(FORBIDDEN);
    }

    private UserDetails readTarget(UUID id) {
        return store.user(id).orElseThrow(() -> new AccountFailure(NOT_FOUND));
    }

    // Delegated operational permissions must not reach administrators; only an ADMIN may act on one.
    private UserDetails mutableTarget(IdentityAccount actor, UUID id) {
        UserDetails u = target(id);
        if (u.roles().contains("ADMIN") && !actor.roles().contains("ADMIN")) throw new AccountFailure(FORBIDDEN);
        return u;
    }

    public SessionView session(Caller c, UUID id) {
        return sessions(c).stream()
                .filter(s -> s.sessionId().equals(id))
                .findFirst()
                .orElseThrow(() -> new AccountFailure(NOT_FOUND));
    }

    public void revokeOthers(Caller c) {
        caller(c);
        store.revokeOthers(c.userId(), c.sessionId());
        store.audit(c.userId(), c.userId(), "OTHER_SESSIONS_REVOKED", null, clock.instant());
    }

    public List<SessionView> userSessions(Caller c, UUID id) {
        readAuthorize(c, "identity.sessions.read");
        readTarget(id);
        return store.sessions(id, c.sessionId(), clock.instant());
    }

    public void revokeUserSession(Caller c, UUID id, UUID session, String why) {
        why = reason(why);
        mutableTarget(authorize(c, "identity.sessions.revoke"), id);
        if (!store.ownsSession(id, session)) throw new AccountFailure(NOT_FOUND);
        identity.revokeFamily(session);
        store.audit(c.userId(), id, "ADMIN_SESSION_REVOKED", why, clock.instant());
    }

    public void disableSelf(Caller c, String password) {
        // bcrypt runs before the global administration lock, so a slow or hostile caller cannot stall
        // Google sign-in and every admin operation. A concurrent password change revokes the session,
        // which caller() re-checks under the lock.
        IdentityAccount unlocked = caller(c, false);
        proofs.verify(c.userId(), unlocked.passwordHash(), password, passwords);
        store.lockAdministration();
        IdentityAccount a = caller(c);
        if (a.roles().contains("ADMIN") && store.activeAdmins() <= 1) throw new AccountFailure(LAST_ADMIN);
        store.setStatus(c.userId(), "DISABLED", clock.instant());
        store.invalidate(c.userId(), clock.instant());
        store.audit(c.userId(), c.userId(), "SELF_DISABLED", null, clock.instant());
    }

    public void setDisabled(Caller c, UUID id, boolean disabled, String why) {
        why = reason(why);
        UserDetails u = mutableTarget(authorize(c, "identity.users.status"), id);
        if (disabled && u.status().equals("DISABLED")) return;
        if (!disabled && !u.status().equals("DISABLED")) throw new AccountFailure(STATE_CONFLICT);
        if (disabled
                && u.status().equals("ACTIVE")
                && u.emailVerified()
                && u.roles().contains("ADMIN")
                && store.activeAdmins() <= 1) throw new AccountFailure(LAST_ADMIN);
        store.setStatus(id, disabled ? "DISABLED" : "ACTIVE", clock.instant());
        store.invalidate(id, clock.instant());
        store.audit(c.userId(), id, disabled ? "USER_DISABLED" : "USER_ENABLED", why, clock.instant());
    }

    public RoleView role(Caller c, String role) {
        return roles(c).stream()
                .filter(r -> r.code().equals(role))
                .findFirst()
                .orElseThrow(() -> new AccountFailure(NOT_FOUND));
    }

    public List<PermissionView> permissions(Caller c) {
        readAdmin(c);
        return store.permissions();
    }

    public List<PermissionView> rolePermissions(Caller c, String role) {
        role(c, role);
        return store.rolePermissions(role);
    }

    public void assignPermission(Caller c, String role, String permission, boolean assigned, String why) {
        why = reason(why);
        admin(c);
        if (store.roles().stream().noneMatch(r -> r.code().equals(role))) throw new AccountFailure(NOT_FOUND);
        if (store.permissions().stream().noneMatch(p -> p.code().equals(permission)))
            throw new AccountFailure(NOT_FOUND);
        // ADMIN is a fixed recovery role; only operational permissions are delegable.
        if (role.equals("ADMIN")) throw new AccountFailure(STATE_CONFLICT);
        if (store.rolePermissions(role).stream().anyMatch(p -> p.code().equals(permission)) == assigned) return;
        store.setPermission(role, permission, assigned, clock.instant());
        // Permissions are read from the DB on every authorized operation; sessions remain valid.
        store.audit(
                c.userId(),
                c.userId(),
                (assigned ? "PERMISSION_GRANTED:" : "PERMISSION_REVOKED:") + role + ":" + permission,
                why,
                clock.instant());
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
        proofs.verify(c.userId(), a.passwordHash(), current, passwords);
        identity.resetPassword(c.userId(), passwords.encode(PasswordPolicy.validateNewPassword(next)), clock.instant());
        store.audit(c.userId(), c.userId(), "PASSWORD_CHANGED", null, clock.instant());
    }

    public List<SessionView> sessions(Caller c) {
        caller(c, false);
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
        readAuthorize(c, "identity.users.read");
        if (page < 0 || size < 1 || size > 100 || page > 1000000) throw new AccountFailure(INVALID_INPUT);
        return store.users(
                email == null
                        ? null
                        : EmailIdentifierNormalizer.normalize(email).normalized(),
                page,
                size);
    }

    public UserDetails user(Caller c, UUID id) {
        readAuthorize(c, "identity.users.read");
        return readTarget(id);
    }

    public void setLocked(Caller c, UUID id, boolean locked, String why) {
        why = reason(why);
        UserDetails u = mutableTarget(authorize(c, "identity.users.status"), id);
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
        mutableTarget(authorize(c, "identity.sessions.revoke"), id);
        store.revokeAll(id);
        store.audit(c.userId(), id, "ADMIN_SESSIONS_REVOKED", why, clock.instant());
    }

    public List<RoleView> roles(Caller c) {
        readAdmin(c);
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
        // Gaining a role never makes an existing token unsafe: it just lacks the new role until the next
        // refresh, so the user keeps their sessions. Losing a role must cut every token that still carries
        // it. A new administrator also gets a fresh login, since that role is what the last-admin guard counts.
        if (assigned && !role.equals("ADMIN")) store.bumpVersion(id, clock.instant());
        else store.invalidate(id, clock.instant());
        store.audit(c.userId(), id, (assigned ? "ROLE_GRANTED:" : "ROLE_REVOKED:") + role, why, clock.instant());
    }

    public TutorRoleChange applyTutorVerification(UUID id, boolean verified, UUID decidedBy) {
        // Same user lock as login, refresh and admin role changes, so a concurrent change cannot interleave.
        if (identity.lockUser(id).isEmpty()) return TutorRoleChange.UNKNOWN_USER;
        UserDetails u = store.user(id).orElse(null);
        if (u == null) return TutorRoleChange.UNKNOWN_USER;
        if (u.roles().contains("TUTOR") == verified) return TutorRoleChange.UNCHANGED;
        var now = clock.instant();
        store.setRole(id, "TUTOR", verified, now);
        // A grant waits for the next refresh but must still move the access-context version Profile compares;
        // a revoked tutor must not keep a token that still says TUTOR.
        if (verified) store.bumpVersion(id, now);
        else store.invalidate(id, now);
        // The audit actor must be an Identity user: the deciding admin, else the target itself.
        UUID actor = decidedBy != null && store.user(decidedBy).isPresent() ? decidedBy : id;
        store.audit(
                actor,
                id,
                (verified ? "ROLE_GRANTED:" : "ROLE_REVOKED:") + "TUTOR",
                "PROFILE_TUTOR_VERIFICATION decidedBy=" + decidedBy,
                now);
        return verified ? TutorRoleChange.GRANTED : TutorRoleChange.REVOKED;
    }

    public AccessContext accessContext(UUID id) {
        UserDetails u = readTarget(id);
        return new AccessContext(id, u.roles(), u.status().equals("ACTIVE") && u.emailVerified(), u.version());
    }
}
