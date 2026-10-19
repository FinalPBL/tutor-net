package com.tutornet.profile.domain.certificate;

import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.Values;
import com.tutornet.profile.domain.shared.Values.*;
import java.time.Instant;
import java.util.*;

public final class Certificate {
    public record State(
            UUID id,
            UUID tutorProfileId,
            String certificateName,
            String issuer,
            String objectKey,
            VerificationStatus verificationStatus,
            UUID verifiedByUserId,
            Instant verifiedAt,
            Instant createdAt,
            Instant updatedAt) {}

    private final State original;
    private State state;

    private Certificate(State s) {
        original = s;
        state = s;
    }

    public static Certificate restore(State s) {
        return new Certificate(s);
    }

    public static Certificate create(UUID id, UUID tutor, String name, String issuer, ObjectKey key, Instant now) {
        return new Certificate(new State(
                id,
                tutor,
                Values.text(name, "certificateName", 255, true),
                Values.text(issuer, "issuer", 255, false),
                key.value(),
                VerificationStatus.PENDING,
                null,
                null,
                now,
                now));
    }

    public State original() {
        return original;
    }

    public State snapshot() {
        return state;
    }

    public void metadata(String name, String issuer, Instant now) {
        state = new State(
                state.id(),
                state.tutorProfileId(),
                Values.text(name, "certificateName", 255, true),
                Values.text(issuer, "issuer", 255, false),
                state.objectKey(),
                VerificationStatus.PENDING,
                null,
                null,
                state.createdAt(),
                now);
    }

    public void replace(ObjectKey key, Instant now) {
        state = new State(
                state.id(),
                state.tutorProfileId(),
                state.certificateName(),
                state.issuer(),
                key.value(),
                VerificationStatus.PENDING,
                null,
                null,
                state.createdAt(),
                now);
    }

    public void decide(VerificationStatus decision, UUID actor, Instant now) {
        state = new State(
                state.id(),
                state.tutorProfileId(),
                state.certificateName(),
                state.issuer(),
                state.objectKey(),
                state.verificationStatus().decide(decision),
                Objects.requireNonNull(actor),
                now,
                state.createdAt(),
                now);
    }

    public void resubmit(Instant now) {
        state = new State(
                state.id(),
                state.tutorProfileId(),
                state.certificateName(),
                state.issuer(),
                state.objectKey(),
                state.verificationStatus().resubmit(),
                null,
                null,
                state.createdAt(),
                now);
    }

    public ProfileChanged changed(UUID user) {
        return new ProfileChanged(user, ProfileChanged.Kind.PROFILE);
    }
}
