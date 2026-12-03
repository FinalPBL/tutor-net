package com.tutornet.scheduling.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SchedulingDomainTest {
    @Test
    void availabilityRejectsAnIntervalThatEndsBeforeItStarts() {
        Instant start = Instant.parse("2026-12-04T09:00:00Z");

        assertThatThrownBy(() -> new Availability(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        start,
                        start.minusSeconds(60),
                        ZoneId.of("Asia/Ho_Chi_Minh"),
                        Availability.Status.ACTIVE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("endsAt");
    }

    @Test
    void sessionCompletionRequiresBothParticipants() {
        Session session = Session.requested(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.parse("2026-12-04T09:00:00Z"),
                Instant.parse("2026-12-04T10:00:00Z"),
                ZoneId.of("Asia/Ho_Chi_Minh"),
                Instant.parse("2026-12-03T09:00:00Z"));

        session = session.confirmTutor(Instant.parse("2026-12-03T09:01:00Z"));
        session = session.confirmCompletion(session.learnerUserId(), true, Instant.parse("2026-12-04T10:05:00Z"));

        org.assertj.core.api.Assertions.assertThat(session.status()).isEqualTo(Session.Status.CONFIRMED);
        org.assertj.core.api.Assertions.assertThat(session.reviewEligible()).isFalse();
    }
}
