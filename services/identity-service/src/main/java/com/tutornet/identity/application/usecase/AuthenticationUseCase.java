package com.tutornet.identity.application.usecase;

import static com.tutornet.identity.application.usecase.AuthFailure.Code.*;

import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.*;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/** All entry points are transactionally wrapped by the infrastructure configuration. */
public final class AuthenticationUseCase implements AuthOperations {
    private final IdentityStore store;
    private final PasswordHasher passwords;
    private final AuthTokens tokens;
    private final IdentityMail mail;
    private final IdentityProvisioningEventPublisher provisioningEvents;
    private final Clock clock;
    private final Duration accessTtl, refreshTtl, verificationTtl, resetTtl;

    public AuthenticationUseCase(
            IdentityStore store,
            PasswordHasher passwords,
            AuthTokens tokens,
            IdentityMail mail,
            IdentityProvisioningEventPublisher provisioningEvents,
            Clock clock,
            Duration accessTtl,
            Duration refreshTtl,
            Duration verificationTtl,
            Duration resetTtl) {
        this.store = store;
        this.passwords = passwords;
        this.tokens = tokens;
        this.mail = mail;
        this.provisioningEvents = provisioningEvents;
        this.clock = clock;
        this.accessTtl = accessTtl;
        this.refreshTtl = refreshTtl;
        this.verificationTtl = verificationTtl;
        this.resetTtl = resetTtl;
    }

    @Override
    public void register(String email) {
        String normalized = EmailIdentifierNormalizer.normalize(email).normalized();
        String raw = tokens.opaque();
        if (!store.addRegistration(
                normalized, tokens.hash(raw), clock.instant(), clock.instant().plus(verificationTtl))) return;
        boolean eligible = store.registrationEligible(normalized);
        mail.send(normalized, eligible ? "COMPLETE_REGISTRATION" : "ACCOUNT_EXISTS", eligible ? raw : "");
    }

    @Override
    public Registration completeRegistration(String raw, String password) {
        // BCrypt precedes registration/user locks; the token is checked again under its email lock.
        String hash = passwords.encode(PasswordPolicy.validateNewPassword(password));
        var pending = store.lockRegistration(tokens.hash(raw)).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        if (pending.consumed() || !pending.expiresAt().isAfter(clock.instant())) throw new AuthFailure(INVALID_TOKEN);
        IdentityStore.RegistrationResult result = store.register(pending.email(), hash, clock.instant());
        IdentityAccount account = result.account();
        store.verifyEmail(account.userId(), clock.instant());
        store.consumeRegistrations(pending.email());
        if (result.created()) provisioningEvents.publish(account.userId(), null);
        return new Registration(account.userId(), account.accountId());
    }

    @Override
    public Tokens login(String email, String password) {
        String normalized;
        try {
            normalized = email != null && email.contains("@")
                    ? EmailIdentifierNormalizer.normalize(email).normalized()
                    : Username.normalize(email);
        } catch (InvalidEmailIdentifierException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new AuthFailure(AUTHENTICATION_FAILED);
        }
        String candidate;
        try {
            candidate = PasswordPolicy.prepareVerificationCandidate(password);
        } catch (InvalidPasswordException e) {
            throw new AuthFailure(AUTHENTICATION_FAILED);
        }
        IdentityAccount account = store.lockByEmail(normalized).orElse(null);
        if (account == null || account.passwordHash() == null) {
            passwords.dummyCheck(candidate);
            throw new AuthFailure(AUTHENTICATION_FAILED);
        }
        boolean matches = passwords.matches(candidate, account.passwordHash());
        if (!matches || !account.active() || !account.verified()) throw new AuthFailure(AUTHENTICATION_FAILED);
        store.recordLogin(account.userId(), "LOCAL", clock.instant());
        return issue(account, tokens.familyId(), clock.instant().plus(refreshTtl));
    }

    @Override
    public Tokens refresh(String raw) {
        String hash = tokens.hash(raw);
        SessionToken snapshot = store.session(hash).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        IdentityAccount account = store.lockUser(snapshot.userId()).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        // Re-read after the user lock: refresh/reset/logout are serialized for this user.
        SessionToken session = store.session(hash).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        if (session.consumed()) {
            store.revokeFamily(session.familyId());
            throw new RefreshReuseException();
        }
        if (!session.usable(clock.instant())
                || !account.active()
                || !account.verified()
                || session.authVersion() != account.authVersion()) throw new AuthFailure(INVALID_TOKEN);
        store.consumeSession(hash);
        return issue(account, session.familyId(), session.expiresAt());
    }

    @Override
    public void logout(String raw) {
        store.session(tokens.hash(raw)).ifPresent(session -> {
            store.lockUser(session.userId());
            store.revokeFamily(session.familyId());
        });
    }

    @Override
    public void requestVerification(String email) {
        register(email);
    }

    @Override
    public void requestReset(String email) {
        request(email, "RESET_PASSWORD", resetTtl);
    }

    private void request(String email, String purpose, Duration ttl) {
        store.lockByEmail(EmailIdentifierNormalizer.normalize(email).normalized())
                .ifPresent(account -> {
                    if (!account.active() || account.passwordHash() == null) return;
                    if (store.actionRecentlySent(
                            account.userId(), purpose, clock.instant().minusSeconds(60))) return;
                    sendAction(account, purpose, ttl);
                });
    }

    private void sendAction(IdentityAccount account, String purpose, Duration ttl) {
        String raw = tokens.opaque();
        store.addAction(
                new ActionToken(
                        tokens.hash(raw),
                        account.userId(),
                        purpose,
                        account.authVersion(),
                        clock.instant().plus(ttl),
                        false),
                clock.instant());
        mail.send(account.email(), purpose, raw);
    }

    @Override
    public void verify(String raw) {
        // Legacy links must never activate a password chosen before proof of email ownership.
        throw new AuthFailure(INVALID_TOKEN);
    }

    @Override
    public void reset(String raw, String password) {
        String normalized = PasswordPolicy.validateNewPassword(password);
        ActionToken action = lockAction(raw, "RESET_PASSWORD");
        store.consumeAction(action.hash());
        store.resetPassword(action.userId(), passwords.encode(normalized), clock.instant());
        // A valid one-time token delivered to this email proves ownership.
        store.verifyEmail(action.userId(), clock.instant());
    }

    private ActionToken lockAction(String raw, String purpose) {
        String hash = tokens.hash(raw);
        ActionToken snapshot = store.action(hash).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        IdentityAccount account = store.lockUser(snapshot.userId()).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        ActionToken action = store.action(hash).orElseThrow(() -> new AuthFailure(INVALID_TOKEN));
        if (!account.active() || !action.usable(purpose, clock.instant(), account.authVersion()))
            throw new AuthFailure(INVALID_TOKEN);
        return action;
    }

    @Override
    public UserView me(UUID userId) {
        IdentityAccount account = store.findUser(userId).orElseThrow(() -> new AuthFailure(AUTHENTICATION_FAILED));
        if (!account.active() || !account.verified()) throw new AuthFailure(AUTHENTICATION_FAILED);
        return new UserView(account.userId(), account.email(), account.roles());
    }

    public int purgeExpiredTokens() {
        return store.deleteExpiredTokens(clock.instant(), 500);
    }

    private Tokens issue(IdentityAccount account, UUID family, java.time.Instant expires) {
        String raw = tokens.opaque();
        store.addSession(
                new SessionToken(
                        tokens.hash(raw), account.userId(), family, account.authVersion(), expires, false, false),
                clock.instant());
        return new Tokens(tokens.access(account, family, clock.instant()), raw, "Bearer", accessTtl.toSeconds());
    }
}
