package com.tutornet.identity.application.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.port.in.AuthOperations;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.IdentityAccount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthenticationProvisioningEventTest {
    private final IdentityStore store = mock(IdentityStore.class);
    private final PasswordHasher passwords = mock(PasswordHasher.class);
    private final AuthTokens tokens = mock(AuthTokens.class);
    private final IdentityMail mail = mock(IdentityMail.class);
    private final IdentityProvisioningEventPublisher publisher = mock(IdentityProvisioningEventPublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final AuthenticationUseCase auth = new AuthenticationUseCase(
            store,
            passwords,
            tokens,
            mail,
            publisher,
            clock,
            Duration.ofMinutes(10),
            Duration.ofDays(30),
            Duration.ofDays(1),
            Duration.ofMinutes(15));

    @Test
    void resendDoesNotQueueVerificationPastCleanupAge() {
        var account = unverifiedAccount();
        when(store.lockByEmail(account.email())).thenReturn(Optional.of(account));
        when(store.userCreatedBefore(account.userId(), clock.instant().minus(Duration.ofDays(7))))
                .thenReturn(true);
        when(tokens.opaque()).thenReturn("verification-token");
        when(tokens.hash("verification-token")).thenReturn("verification-hash");

        auth.requestVerification(account.email());

        verify(store, never()).addAction(any(), any());
        verifyNoInteractions(mail);
    }

    @Test
    void resendQueuesVerificationForEligibleUnverifiedAccount() {
        var account = unverifiedAccount();
        when(store.lockByEmail(account.email())).thenReturn(Optional.of(account));
        when(tokens.opaque()).thenReturn("verification-token");
        when(tokens.hash("verification-token")).thenReturn("verification-hash");

        auth.requestVerification(account.email());

        verify(store)
                .addAction(
                        argThat(action -> action.userId().equals(account.userId())
                                && action.purpose().equals("VERIFY_EMAIL")),
                        eq(clock.instant()));
        verify(mail).send(account.email(), "VERIFY_EMAIL", "verification-token");
    }

    private IdentityAccount unverifiedAccount() {
        return new IdentityAccount(
                UUID.randomUUID(), UUID.randomUUID(), "a@example.test", "hash", false, "ACTIVE", 1, List.of("LEARNER"));
    }

    @Test
    void publishesCreatedEventForNewRegistration() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(passwords.encode(any())).thenReturn("hash");
        when(store.register("a@example.test", "hash", clock.instant()))
                .thenReturn(new IdentityStore.RegistrationResult(
                        new IdentityAccount(
                                userId, accountId, "a@example.test", "hash", false, "ACTIVE", 1, List.of("LEARNER")),
                        true));
        when(tokens.opaque()).thenReturn("token");
        when(tokens.hash("token")).thenReturn("token-hash");

        AuthOperations.Registration result = auth.register("a@example.test", "A strong passphrase 2026!");

        org.assertj.core.api.Assertions.assertThat(result.userId()).isEqualTo(userId);
        verify(publisher).publish(eq(userId), isNull());
    }

    @Test
    void doesNotPublishCreatedEventWhenRegistrationReclaimsUnverifiedAccount() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        when(passwords.encode(any())).thenReturn("hash");
        when(store.register("a@example.test", "hash", clock.instant()))
                .thenReturn(
                        new IdentityStore.RegistrationResult(
                                new IdentityAccount(
                                        userId,
                                        accountId,
                                        "a@example.test",
                                        "hash",
                                        false,
                                        "ACTIVE",
                                        1,
                                        List.of("LEARNER")),
                                true),
                        new IdentityStore.RegistrationResult(
                                new IdentityAccount(
                                        userId,
                                        accountId,
                                        "a@example.test",
                                        "hash",
                                        false,
                                        "ACTIVE",
                                        1,
                                        List.of("LEARNER")),
                                false));
        when(tokens.opaque()).thenReturn("verification-token", "unrecoverable-password", "reset-token");
        when(passwords.encode("unrecoverable-password")).thenReturn("disabled-hash");
        when(tokens.hash(any())).thenAnswer(call -> call.getArgument(0) + "-hash");
        when(store.lockUser(userId))
                .thenReturn(java.util.Optional.of(new IdentityAccount(
                        userId, accountId, "a@example.test", "disabled-hash", false, "ACTIVE", 2, List.of("LEARNER"))));

        auth.register("a@example.test", "A strong passphrase 2026!");
        auth.register("a@example.test", "A strong passphrase 2026!");

        var order = inOrder(store, mail);
        order.verify(store).disableUnverifiedCredential(userId, "disabled-hash", clock.instant());
        order.verify(store).lockUser(userId);
        order.verify(store)
                .addAction(
                        argThat(action -> action.purpose().equals("RESET_PASSWORD")
                                && action.authVersion() == 2
                                && action.hash().equals("reset-token-hash")),
                        eq(clock.instant()));
        order.verify(mail).send("a@example.test", "RESET_PASSWORD", "reset-token");

        verify(publisher).publish(eq(userId), isNull());
    }

    @Test
    void repeatedRegistrationOfUnverifiedEmailIsThrottled() {
        UUID userId = UUID.randomUUID();
        when(passwords.encode(any())).thenReturn("hash");
        when(store.register("a@example.test", "hash", clock.instant()))
                .thenReturn(new IdentityStore.RegistrationResult(
                        new IdentityAccount(
                                userId,
                                UUID.randomUUID(),
                                "a@example.test",
                                "hash",
                                false,
                                "ACTIVE",
                                1,
                                List.of("LEARNER")),
                        false));
        when(store.lockUser(userId))
                .thenReturn(java.util.Optional.of(new IdentityAccount(
                        userId, UUID.randomUUID(), "a@example.test", "x", false, "ACTIVE", 1, List.of("LEARNER"))));
        when(store.actionRecentlySent(userId, "RESET_PASSWORD", clock.instant().minusSeconds(60)))
                .thenReturn(true);

        auth.register("a@example.test", "A strong passphrase 2026!");

        // Verify links are still killed, but no extra mail and no auth_version bump (live reset links survive).
        verify(store).disableUnverifiedCredential(eq(userId), any(), eq(clock.instant()));
        verify(store, never()).resetPassword(any(), any(), any());
        verifyNoInteractions(mail);
    }
}
