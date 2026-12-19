package com.tutornet.marketplace.domain;

import java.time.Instant;

/** A learner's saved marker for one tutor application. */
public record SavedApplicant(TutorOffer offer, Instant savedAt) {
    public SavedApplicant {
        if (offer == null || savedAt == null) throw new IllegalArgumentException("offer and savedAt are required");
    }
}
