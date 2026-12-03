package com.tutornet.identity.application.usecase;

import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.domain.PasswordPolicy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * FR-ID17: limits wrong current-password proofs per account (default 5 per 15 minutes) on authenticated
 * endpoints, so a stolen access token cannot be used to brute-force the account password. Counters are
 * per instance, like the IP rate limit. The check runs before bcrypt, so a blocked caller costs nothing.
 *
 * <p>Each proof reserves an attempt before bcrypt runs, so concurrent requests cannot all pass the check
 * while earlier proofs are still hashing. A wrong password keeps its reservation, a correct one clears the
 * account's counter, and a hasher failure refunds only its own reservation.
 */
public final class PasswordProofThrottle {
    /** Identity matters: a refund must remove this reservation, not another one made at the same instant. */
    private static final class Attempt {
        final Instant at;

        Attempt(Instant at) {
            this.at = at;
        }
    }

    private final Clock clock;
    private final int maxFailures;
    private final Duration window;
    private final Map<UUID, Deque<Attempt>> failures = new HashMap<>();

    public PasswordProofThrottle(Clock clock, int maxFailures, Duration window) {
        if (maxFailures < 1 || window.isNegative() || window.isZero())
            throw new IllegalArgumentException("Password proof throttle must be positive");
        this.clock = clock;
        this.maxFailures = maxFailures;
        this.window = window;
    }

    public PasswordProofThrottle(Clock clock) {
        this(clock, 5, Duration.ofMinutes(15));
    }

    /** Throws AUTHENTICATION_FAILED on a wrong password and RATE_LIMITED once the budget is spent. */
    public void verify(UUID user, String hash, String password, PasswordHasher passwords) {
        Attempt attempt = reserve(user, clock.instant());
        boolean matches;
        try {
            matches = hash != null && passwords.matches(PasswordPolicy.prepareVerificationCandidate(password), hash);
        } catch (RuntimeException e) {
            refund(user, attempt);
            throw e;
        }
        if (matches) {
            synchronized (this) {
                failures.remove(user);
            }
            return;
        }
        throw new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED);
    }

    private synchronized Attempt reserve(UUID user, Instant now) {
        Deque<Attempt> recent = prune(user, now);
        if (recent != null && recent.size() >= maxFailures) {
            long retry = Math.max(
                    1, Duration.between(now, recent.peekFirst().at.plus(window)).toSeconds());
            throw new AuthFailure(AuthFailure.Code.RATE_LIMITED, retry);
        }
        if (failures.size() >= 10_000) new ArrayList<>(failures.keySet()).forEach(k -> prune(k, now));
        Attempt attempt = new Attempt(now);
        failures.computeIfAbsent(user, k -> new ArrayDeque<>()).addLast(attempt);
        return attempt;
    }

    private synchronized void refund(UUID user, Attempt attempt) {
        Deque<Attempt> recent = failures.get(user);
        if (recent == null) return;
        recent.remove(attempt);
        if (recent.isEmpty()) failures.remove(user);
    }

    private Deque<Attempt> prune(UUID user, Instant now) {
        Deque<Attempt> recent = failures.get(user);
        if (recent == null) return null;
        while (!recent.isEmpty() && !recent.peekFirst().at.plus(window).isAfter(now)) recent.removeFirst();
        if (recent.isEmpty()) {
            failures.remove(user);
            return null;
        }
        return recent;
    }
}
