package com.tutornet.identity.application.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.IdentityAccount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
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
    void registrationRequestOnlyQueuesMailAndNeverCreatesAnAccount() {
        when(tokens.opaque()).thenReturn("token");
        when(tokens.hash("token")).thenReturn("token-hash");
        when(store.addRegistration(eq("a@example.test"), eq("token-hash"), any(), any()))
                .thenReturn(true);
        when(store.registrationEligible("a@example.test")).thenReturn(true);
        auth.register("A@example.test");
        verify(mail).send("a@example.test", "COMPLETE_REGISTRATION", "token");
        verify(store, never()).register(any(), any(), any());
        verifyNoInteractions(passwords, publisher);
    }

    @Test
    void existingAccountGetsGuidanceWithoutAnActionToken() {
        when(tokens.opaque()).thenReturn("token");
        when(tokens.hash("token")).thenReturn("token-hash");
        when(store.addRegistration(eq("a@example.test"), eq("token-hash"), any(), any()))
                .thenReturn(true);
        when(store.registrationEligible("a@example.test")).thenReturn(false);
        auth.register("a@example.test");
        verify(mail).send("a@example.test", "ACCOUNT_EXISTS", "");
        verifyNoInteractions(passwords, publisher);
    }

    @Test
    void cooldownSuppressesMailForAnyAccountState() {
        when(tokens.opaque()).thenReturn("token");
        when(tokens.hash("token")).thenReturn("token-hash");
        auth.register("a@example.test");
        verifyNoInteractions(mail, passwords, publisher);
        verify(store, never()).registrationEligible(any());
    }

    @Test
    void completionPublishesOnlyForNewAccounts() {
        for (boolean created : List.of(true, false)) {
            clearInvocations(publisher);
            UUID userId = UUID.randomUUID(), accountId = UUID.randomUUID();
            when(tokens.hash("token")).thenReturn("token-hash");
            when(store.lockRegistration("token-hash"))
                    .thenReturn(java.util.Optional.of(new IdentityStore.PendingRegistration(
                            "a@example.test", clock.instant().plusSeconds(60), false)));
            when(passwords.encode(any())).thenReturn("hash");
            when(store.register("a@example.test", "hash", clock.instant()))
                    .thenReturn(new IdentityStore.RegistrationResult(
                            new IdentityAccount(
                                    userId,
                                    accountId,
                                    "a@example.test",
                                    "hash",
                                    false,
                                    "ACTIVE",
                                    1,
                                    List.of("LEARNER")),
                            created));
            var result = auth.completeRegistration("token", "A strong passphrase 2026!");
            org.assertj.core.api.Assertions.assertThat(result.userId()).isEqualTo(userId);
            verify(store).verifyEmail(userId, clock.instant());
            if (created) verify(publisher).publish(userId, null);
            else verifyNoInteractions(publisher);
        }
        verify(store, times(2)).consumeRegistrations("a@example.test");
    }
}
