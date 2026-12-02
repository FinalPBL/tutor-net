package com.tutornet.identity.application.usecase;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.port.in.AccountOperations.Caller;
import com.tutornet.identity.application.port.out.*;
import com.tutornet.identity.domain.IdentityAccount;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class IdentityLifecycleUseCaseTest {
    final IdentityStore identity = mock(IdentityStore.class);
    final AccountStore accounts = mock(AccountStore.class);
    final IdentityLifecycleStore store = mock(IdentityLifecycleStore.class);
    final PasswordHasher passwords = mock(PasswordHasher.class);
    final AuthTokens tokens = mock(AuthTokens.class);
    final IdentityMail mail = mock(IdentityMail.class);
    final IdentityProvisioningEventPublisher provisioningEvents = mock(IdentityProvisioningEventPublisher.class);
    final Clock clock = Clock.fixed(Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC);
    final Caller caller = new Caller(UUID.randomUUID(), UUID.randomUUID(), 1);
    final IdentityAccount account = new IdentityAccount(
            caller.userId(), UUID.randomUUID(), "a@example.test", "hash", true, "ACTIVE", 1, List.of("LEARNER"));
    final IdentityLifecycleUseCase use = new IdentityLifecycleUseCase(
            identity,
            accounts,
            store,
            passwords,
            tokens,
            mail,
            provisioningEvents,
            clock,
            Duration.ofMinutes(10),
            Duration.ofDays(30),
            Duration.ofMinutes(7));

    void caller() {
        when(identity.lockUser(caller.userId())).thenReturn(Optional.of(account));
        when(identity.findUser(caller.userId())).thenReturn(Optional.of(account));
        when(identity.sessionActive(caller.userId(), caller.sessionId(), 1, clock.instant()))
                .thenReturn(true);
    }

    @Test
    void emailChangeUsesConfiguredLifetimeAndRequiresPassword() {
        caller();
        assertThatThrownBy(() -> use.requestEmail(caller, "b@example.test", "password"))
                .isInstanceOf(AuthFailure.class);
        verifyNoInteractions(mail);
        when(passwords.matches("password", "hash")).thenReturn(true);
        when(tokens.opaque()).thenReturn("secret");
        when(tokens.hash("secret")).thenReturn("digest");
        use.requestEmail(caller, "b@example.test", "password");
        var capture = ArgumentCaptor.forClass(IdentityLifecycleStore.EmailChange.class);
        verify(store).saveEmailChange(eq(caller.userId()), capture.capture());
        assertThat(capture.getValue().expiresAt()).isEqualTo(clock.instant().plusSeconds(420));
        verify(mail).send("b@example.test", "CHANGE_EMAIL", "secret");
    }

    @Test
    void expiredEmailProofCannotChangeAddress() {
        caller();
        when(store.emailChange(caller.userId()))
                .thenReturn(Optional.of(new IdentityLifecycleStore.EmailChange(
                        "b@example.test", "hash", 1, clock.instant().minusSeconds(60), clock.instant(), false)));
        assertThatThrownBy(() -> use.confirmEmail(caller, "raw")).isInstanceOf(AuthFailure.class);
        verify(store, never()).changeEmail(any(), any(), any(), any());
    }

    @Test
    void listingAccountsDoesNotLockAndStillRequiresLiveSession() {
        caller();
        use.accounts(caller);
        verify(identity, never()).lockUser(any());
        when(identity.sessionActive(caller.userId(), caller.sessionId(), 1, clock.instant()))
                .thenReturn(false);
        assertThatThrownBy(() -> use.accounts(caller)).isInstanceOf(AccountFailure.class);
    }

    @Test
    void verificationFailureNeverStartsGoogleMutation() {
        var google = mock(GoogleIdentity.class);
        var lifecycle = mock(com.tutornet.identity.application.port.in.IdentityLifecycleOperations.class);
        var flow = new GoogleAuthenticationUseCase(google, lifecycle);
        when(google.verify("bad")).thenThrow(new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED));
        assertThatThrownBy(() -> flow.login("bad")).isInstanceOf(AuthFailure.class);
        verifyNoInteractions(lifecycle);
        var proof = new GoogleIdentity.Proof("subject", "a@example.test", true);
        when(google.verify("good")).thenReturn(proof);
        flow.login("good");
        var order = inOrder(google, lifecycle);
        order.verify(google).verify("good");
        order.verify(lifecycle).completeGoogleLogin(proof);
    }

    @Test
    void freshGoogleLoginPublishesCreatedEvent() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var googleAccount = new IdentityAccount(
                userId, accountId, "google@example.test", null, true, "ACTIVE", 1, List.of("LEARNER"));
        var proof = new GoogleIdentity.Proof("subject", "google@example.test", true);
        when(store.googleUser("subject")).thenReturn(Optional.empty());
        when(store.identifierExists("EMAIL", "google@example.test")).thenReturn(false);
        when(store.createGoogle("subject", "google@example.test", clock.instant()))
                .thenReturn(new IdentityLifecycleStore.GoogleCreation(userId, true));
        when(identity.lockUser(userId)).thenReturn(Optional.of(googleAccount));
        when(tokens.familyId()).thenReturn(UUID.randomUUID());
        when(tokens.opaque()).thenReturn("refresh");
        when(tokens.hash("refresh")).thenReturn("refresh-hash");
        when(tokens.access(eq(googleAccount), any(), eq(clock.instant()))).thenReturn("access");

        use.completeGoogleLogin(proof);

        verify(provisioningEvents).publish(userId, null);
    }

    @Test
    void returningGoogleLoginDoesNotPublishCreatedEvent() {
        UUID userId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        var googleAccount = new IdentityAccount(
                userId, accountId, "google@example.test", null, true, "ACTIVE", 1, List.of("LEARNER"));
        var proof = new GoogleIdentity.Proof("subject", "google@example.test", true);
        when(store.googleUser("subject")).thenReturn(Optional.of(userId));
        when(identity.lockUser(userId)).thenReturn(Optional.of(googleAccount));
        when(tokens.familyId()).thenReturn(UUID.randomUUID());
        when(tokens.opaque()).thenReturn("refresh");
        when(tokens.hash("refresh")).thenReturn("refresh-hash");
        when(tokens.access(eq(googleAccount), any(), eq(clock.instant()))).thenReturn("access");

        use.completeGoogleLogin(proof);

        verifyNoInteractions(provisioningEvents);
        verify(store, never()).createGoogle(any(), any(), any());
    }

    @Test
    void linkingAndUnlinkingGoogleDoNotPublishCreatedEvent() {
        caller();
        var proof = new GoogleIdentity.Proof("subject", "google@example.test", true);
        when(passwords.matches("password", "hash")).thenReturn(true);
        when(store.googleUser("subject")).thenReturn(Optional.empty());
        when(store.accounts(caller.userId())).thenReturn(List.of());

        use.completeGoogleLink(caller, proof, "password");
        use.unlinkGoogle(caller, "password");

        verify(provisioningEvents, never()).publish(any(), any());
        verify(store).linkGoogle(caller.userId(), "subject", clock.instant());
        verify(store).unlinkGoogle(caller.userId());
    }

    @Test
    void emailChangeIsThrottledPerUserWhateverTheTarget() {
        caller();
        when(passwords.matches("password", "hash")).thenReturn(true);
        when(store.emailChange(caller.userId()))
                .thenReturn(Optional.of(new IdentityLifecycleStore.EmailChange(
                        "typo@example.test",
                        "old",
                        1,
                        clock.instant().minusSeconds(5),
                        clock.instant().plusSeconds(400),
                        false)));
        // A different address inside the window is refused, not silently dropped.
        assertThatThrownBy(() -> use.requestEmail(caller, "b@example.test", "password"))
                .isInstanceOf(AccountFailure.class)
                .extracting(e -> ((AccountFailure) e).code())
                .isEqualTo(AccountFailure.Code.STATE_CONFLICT);
        // Resending to the same address inside the window is absorbed.
        use.resendEmail(caller);
        verify(mail, never()).send(any(), any(), any());
        verify(store, never()).saveEmailChange(any(), any());
    }
}
