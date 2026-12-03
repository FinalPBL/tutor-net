package com.tutornet.identity.application.usecase;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.identity.application.port.out.PasswordHasher;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PasswordProofThrottleTest {
    final Clock clock = mock(Clock.class);
    final PasswordHasher passwords = mock(PasswordHasher.class);
    final PasswordProofThrottle throttle = new PasswordProofThrottle(clock, 5, Duration.ofMinutes(15));
    final UUID user = UUID.randomUUID();
    final String good = "correct horse battery staple", bad = "wrong horse battery staple";

    PasswordProofThrottleTest() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-02T00:00:00Z"));
        when(passwords.matches(good, "hash")).thenReturn(true);
    }

    AuthFailure.Code attempt(String password) {
        try {
            throttle.verify(user, "hash", password, passwords);
            return null;
        } catch (AuthFailure e) {
            return e.code();
        }
    }

    @Test
    void blocksAfterFiveFailuresEvenWithCorrectPasswordAndSkipsBcrypt() {
        for (int i = 0; i < 5; i++) assertThat(attempt(bad)).isEqualTo(AuthFailure.Code.AUTHENTICATION_FAILED);
        clearInvocations(passwords);
        assertThatThrownBy(() -> throttle.verify(user, "hash", good, passwords))
                .isInstanceOfSatisfying(AuthFailure.class, e -> {
                    assertThat(e.code()).isEqualTo(AuthFailure.Code.RATE_LIMITED);
                    assertThat(e.retryAfterSeconds()).isEqualTo(900);
                });
        verifyNoInteractions(passwords);
        assertThat(throttle).isNotNull();
        assertThatCode(() -> new PasswordProofThrottle(clock).verify(UUID.randomUUID(), "hash", good, passwords))
                .doesNotThrowAnyException();
    }

    @Test
    void windowExpiresAndSuccessResetsTheCounter() {
        for (int i = 0; i < 4; i++) attempt(bad);
        assertThat(attempt(good)).isNull();
        for (int i = 0; i < 4; i++) assertThat(attempt(bad)).isEqualTo(AuthFailure.Code.AUTHENTICATION_FAILED);
        assertThat(attempt(good)).isNull();
        for (int i = 0; i < 5; i++) attempt(bad);
        assertThat(attempt(good)).isEqualTo(AuthFailure.Code.RATE_LIMITED);
        when(clock.instant()).thenReturn(Instant.parse("2026-12-02T00:15:00Z"));
        assertThat(attempt(good)).isNull();
    }

    @Test
    void attemptsStillHashingCountAgainstConcurrentRequests() {
        String slow = "slow horse battery staple";
        var nested = new java.util.ArrayList<AuthFailure.Code>();
        when(passwords.matches(slow, "hash")).thenAnswer(inv -> {
            // While this proof is still hashing, other requests arrive for the same account.
            for (int i = 0; i < 5; i++) nested.add(attempt(bad));
            return false;
        });
        assertThat(attempt(slow)).isEqualTo(AuthFailure.Code.AUTHENTICATION_FAILED);
        assertThat(nested)
                .containsExactly(
                        AuthFailure.Code.AUTHENTICATION_FAILED,
                        AuthFailure.Code.AUTHENTICATION_FAILED,
                        AuthFailure.Code.AUTHENTICATION_FAILED,
                        AuthFailure.Code.AUTHENTICATION_FAILED,
                        AuthFailure.Code.RATE_LIMITED);
        assertThat(attempt(good)).isEqualTo(AuthFailure.Code.RATE_LIMITED);
    }

    @Test
    void hasherFailureRefundsOnlyItsOwnReservation() {
        String broken = "broken horse battery staple";
        when(passwords.matches(broken, "hash")).thenThrow(new IllegalStateException("hasher down"));
        for (int i = 0; i < 4; i++) attempt(bad);
        assertThatThrownBy(() -> attempt(broken)).isInstanceOf(IllegalStateException.class);
        assertThat(attempt(bad)).isEqualTo(AuthFailure.Code.AUTHENTICATION_FAILED);
        assertThat(attempt(good)).isEqualTo(AuthFailure.Code.RATE_LIMITED);
    }
}
