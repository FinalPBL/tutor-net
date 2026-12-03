package com.tutornet.identity.application.usecase;

import static com.tutornet.identity.application.usecase.AccountFailure.Code.*;

import com.tutornet.identity.application.port.in.*;
import com.tutornet.identity.application.port.in.AccountOperations.Caller;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.application.port.out.IdentityLifecycleStore.EmailChange;
import com.tutornet.identity.domain.*;
import java.time.*;
import java.util.*;

public final class IdentityLifecycleUseCase implements IdentityLifecycleOperations {
    private final IdentityStore identity;
    private final AccountStore accounts;
    private final IdentityLifecycleStore store;
    private final PasswordHasher passwords;
    private final AuthTokens tokens;
    private final IdentityMail mail;
    private final IdentityProvisioningEventPublisher provisioningEvents;
    private final Clock clock;
    private final Duration accessTtl, refreshTtl, emailChangeTtl;
    private final PasswordProofThrottle proofs;

    public IdentityLifecycleUseCase(
            IdentityStore identity,
            AccountStore accounts,
            IdentityLifecycleStore store,
            PasswordHasher passwords,
            AuthTokens tokens,
            IdentityMail mail,
            IdentityProvisioningEventPublisher provisioningEvents,
            Clock clock,
            Duration accessTtl,
            Duration refreshTtl,
            Duration emailChangeTtl) {
        this(
                identity,
                accounts,
                store,
                passwords,
                tokens,
                mail,
                provisioningEvents,
                clock,
                accessTtl,
                refreshTtl,
                emailChangeTtl,
                new PasswordProofThrottle(clock));
    }

    public IdentityLifecycleUseCase(
            IdentityStore identity,
            AccountStore accounts,
            IdentityLifecycleStore store,
            PasswordHasher passwords,
            AuthTokens tokens,
            IdentityMail mail,
            IdentityProvisioningEventPublisher provisioningEvents,
            Clock clock,
            Duration accessTtl,
            Duration refreshTtl,
            Duration emailChangeTtl,
            PasswordProofThrottle proofs) {
        this.proofs = proofs;
        this.identity = identity;
        this.accounts = accounts;
        this.store = store;
        this.passwords = passwords;
        this.tokens = tokens;
        this.mail = mail;
        this.provisioningEvents = provisioningEvents;
        this.clock = clock;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.emailChangeTtl = emailChangeTtl;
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

    private void proof(IdentityAccount a, String password) {
        proofs.verify(a.userId(), a.passwordHash(), password, passwords);
    }

    private String usernameValue(String raw) {
        try {
            return Username.normalize(raw);
        } catch (IllegalArgumentException e) {
            throw new AccountFailure(INVALID_INPUT);
        }
    }

    public Availability availability(String raw) {
        String name = usernameValue(raw);
        return new Availability(name, !store.identifierExists("USERNAME", name));
    }

    public void username(Caller c, String raw, String password) {
        IdentityAccount a = caller(c);
        proof(a, password);
        store.username(a.accountId(), usernameValue(raw), clock.instant());
        accounts.invalidate(c.userId(), clock.instant());
        accounts.audit(c.userId(), c.userId(), "USERNAME_CHANGED", null, clock.instant());
    }

    public void requestEmail(Caller c, String email, String password) {
        IdentityAccount a = caller(c);
        proof(a, password);
        String normalized = EmailIdentifierNormalizer.normalize(email).normalized();
        if (normalized.equals(a.email()) || store.identifierExists("EMAIL", normalized))
            throw new AccountFailure(STATE_CONFLICT);
        sendEmail(a, normalized);
    }

    private void sendEmail(IdentityAccount a, String email) {
        var previous = store.emailChange(a.userId());
        // One mail per user per 60s whatever the target, so the endpoint cannot relay spam.
        // Resending to the same address is silently absorbed; a different address is refused
        // instead of reporting a success that sent nothing.
        if (previous.isPresent()
                && !previous.get().consumed()
                && previous.get().version() == a.authVersion()
                && previous.get().createdAt().isAfter(clock.instant().minusSeconds(60))) {
            if (previous.get().email().equals(email)) return;
            throw new AccountFailure(STATE_CONFLICT);
        }
        String raw = tokens.opaque();
        store.saveEmailChange(
                a.userId(),
                new EmailChange(
                        email,
                        tokens.hash(raw),
                        a.authVersion(),
                        clock.instant(),
                        clock.instant().plus(emailChangeTtl),
                        false));
        mail.send(email, "CHANGE_EMAIL", raw);
    }

    public void resendEmail(Caller c) {
        IdentityAccount a = caller(c);
        EmailChange change = store.emailChange(c.userId()).orElseThrow(() -> new AccountFailure(NOT_FOUND));
        if (change.consumed() || change.version() != a.authVersion()) throw new AccountFailure(STATE_CONFLICT);
        sendEmail(a, change.email());
    }

    public void confirmEmail(Caller c, String raw) {
        IdentityAccount a = caller(c);
        EmailChange change =
                store.emailChange(c.userId()).orElseThrow(() -> new AuthFailure(AuthFailure.Code.INVALID_TOKEN));
        if (change.consumed()
                || change.version() != a.authVersion()
                || !change.expiresAt().isAfter(clock.instant())
                || !change.hash().equals(tokens.hash(raw))) throw new AuthFailure(AuthFailure.Code.INVALID_TOKEN);
        store.changeEmail(c.userId(), a.accountId(), change.email(), clock.instant());
        accounts.invalidate(c.userId(), clock.instant());
        accounts.audit(c.userId(), c.userId(), "EMAIL_CHANGED", null, clock.instant());
    }

    public List<LoginAccount> accounts(Caller c) {
        caller(c, false);
        return store.accounts(c.userId());
    }

    public AuthOperations.Tokens completeGoogleLogin(GoogleIdentity.Proof p) {
        // Serialize subject creation/linking with administrative account mutations.
        accounts.lockAdministration();
        Optional<UUID> existing = store.googleUser(p.subject());
        UUID id;
        boolean created = false;
        if (existing.isPresent()) {
            id = existing.get();
        } else {
            if (!p.authoritativeEmail() || store.identifierExists("EMAIL", p.email()))
                throw new AccountFailure(STATE_CONFLICT);
            var result = store.createGoogle(p.subject(), p.email(), clock.instant());
            id = result.userId();
            created = result.created();
        }
        if (created) provisioningEvents.publish(id, null);
        IdentityAccount a =
                identity.lockUser(id).orElseThrow(() -> new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED));
        if (!a.active() || !a.verified()) throw new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED);
        identity.recordLogin(id, "GOOGLE", clock.instant());
        UUID family = tokens.familyId();
        String refresh = tokens.opaque();
        identity.addSession(
                new SessionToken(
                        tokens.hash(refresh),
                        id,
                        family,
                        a.authVersion(),
                        clock.instant().plus(refreshTtl),
                        false,
                        false),
                clock.instant());
        return new AuthOperations.Tokens(
                tokens.access(a, family, clock.instant()), refresh, "Bearer", accessTtl.toSeconds());
    }

    public void completeGoogleLink(Caller c, GoogleIdentity.Proof p, String password) {
        // bcrypt before the global administration lock; caller() re-checks the session under the lock.
        proof(caller(c, false), password);
        accounts.lockAdministration();
        IdentityAccount a = caller(c);
        Optional<UUID> owner = store.googleUser(p.subject());
        if (owner.isPresent()) {
            if (owner.get().equals(c.userId())) return;
            throw new AccountFailure(STATE_CONFLICT);
        }
        if (store.accounts(c.userId()).stream().anyMatch(v -> v.provider().equals("GOOGLE")))
            throw new AccountFailure(STATE_CONFLICT);
        store.linkGoogle(c.userId(), p.subject(), clock.instant());
        accounts.invalidate(c.userId(), clock.instant());
        accounts.audit(c.userId(), c.userId(), "GOOGLE_LINKED", null, clock.instant());
    }

    public void unlinkGoogle(Caller c, String password) {
        IdentityAccount unlocked = caller(c, false);
        if (unlocked.passwordHash() == null) throw new AccountFailure(STATE_CONFLICT);
        proof(unlocked, password);
        accounts.lockAdministration();
        IdentityAccount a = caller(c);
        if (a.passwordHash() == null) throw new AccountFailure(STATE_CONFLICT);
        store.unlinkGoogle(c.userId());
        accounts.invalidate(c.userId(), clock.instant());
        accounts.audit(c.userId(), c.userId(), "GOOGLE_UNLINKED", null, clock.instant());
    }
}
