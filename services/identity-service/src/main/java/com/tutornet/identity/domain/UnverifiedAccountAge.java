package com.tutornet.identity.domain;

import java.time.Duration;
import java.time.Instant;

public final class UnverifiedAccountAge {
    private static final Duration DEFAULT_MAX_AGE = Duration.ofDays(7);

    private UnverifiedAccountAge() {}

    public static Instant cutoff(Instant now, Duration verificationTtl) {
        // Keep the maximum age at least as long as the initial verification link lifetime.
        Duration maxAge = verificationTtl.compareTo(DEFAULT_MAX_AGE) > 0 ? verificationTtl : DEFAULT_MAX_AGE;
        return now.minus(maxAge);
    }
}
