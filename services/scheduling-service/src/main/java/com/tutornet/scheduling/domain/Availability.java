package com.tutornet.scheduling.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

/** A tutor-owned bookable interval expressed in UTC with its originating IANA zone. */
public record Availability(
        UUID id, UUID tutorUserId, Instant startsAt, Instant endsAt, ZoneId timeZone, Status status) {
    public enum Status {
        ACTIVE,
        CANCELLED
    }

    public Availability {
        if (id == null
                || tutorUserId == null
                || startsAt == null
                || endsAt == null
                || timeZone == null
                || status == null) throw new IllegalArgumentException("Availability fields are required");
        if (!endsAt.isAfter(startsAt)) throw new IllegalArgumentException("endsAt must be after startsAt");
    }

    public Availability cancel() {
        return new Availability(id, tutorUserId, startsAt, endsAt, timeZone, Status.CANCELLED);
    }
}
