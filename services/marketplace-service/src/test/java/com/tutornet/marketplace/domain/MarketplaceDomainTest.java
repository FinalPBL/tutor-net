package com.tutornet.marketplace.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.marketplace.domain.OpportunityDetails.FeeUnit;
import com.tutornet.marketplace.domain.OpportunityDetails.TeachingMode;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MarketplaceDomainTest {

    private final Instant now = Instant.parse("2026-11-02T08:00:00Z");
    private final UUID learner = UUID.randomUUID();
    private final UUID tutor = UUID.randomUUID();

    static OpportunityDetails details(BigDecimal fee, FeeUnit unit, Set<TimePreference> times) {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "  Grade 10 maths  ",
                "Need help with algebra",
                TeachingMode.ONLINE,
                null,
                null,
                "Google Meet",
                2,
                null,
                fee,
                unit,
                false,
                null,
                times);
    }

    private TutoringOpportunity open() {
        return TutoringOpportunity.open(UUID.randomUUID(), learner, details(null, null, Set.of()), now);
    }

    private static String codeOf(Runnable action) {
        try {
            action.run();
        } catch (DomainException e) {
            return e.code();
        }
        throw new AssertionError("expected a DomainException");
    }

    @Test
    void descriptionIsOptionalAndBlankBecomesNull() {
        OpportunityDetails d = new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Maths",
                "   ",
                TeachingMode.BOTH,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                null,
                null);
        assertThat(d.description()).isNull();
        assertThat(d.teachingMode()).isEqualTo(TeachingMode.BOTH);
    }

    @Test
    void teachingModesMatchTheSharedContract() {
        // Profile, Search (expands BOTH to ONLINE + OFFLINE) and the frontend all use these names.
        assertThat(TeachingMode.values()).extracting(Enum::name).containsExactly("ONLINE", "OFFLINE", "BOTH");
    }

    @Test
    void detailsAreTrimmedAndValidated() {
        assertThat(details(null, null, null).title()).isEqualTo("Grade 10 maths");
        assertThat(codeOf(() -> details(BigDecimal.TEN, null, Set.of()))).isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(() -> details(new BigDecimal("-1"), FeeUnit.HOUR, Set.of())))
                .isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(() -> details(new BigDecimal("1.234"), FeeUnit.HOUR, Set.of())))
                .isEqualTo("VALIDATION_FAILED");
        assertThat(codeOf(() -> new TimePreference(DayOfWeek.MONDAY, LocalTime.of(18, 0), LocalTime.of(17, 0))))
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void onlyOwnerCancelsAndOnlyOnce() {
        TutoringOpportunity opportunity = open();

        assertThat(codeOf(() -> opportunity.cancel(tutor, now))).isEqualTo("FORBIDDEN");
        opportunity.cancel(learner, now);
        assertThat(opportunity.status()).isEqualTo(TutoringOpportunity.Status.CANCELLED);
        assertThat(codeOf(() -> opportunity.cancel(learner, now))).isEqualTo("INVALID_STATE");
    }

    @Test
    void onlyOwnerUpdatesOpenOpportunityAndClosedRequestsCannotChange() {
        TutoringOpportunity opportunity = open();
        OpportunityDetails replacement = details(null, null, Set.of());

        assertThat(codeOf(() -> opportunity.update(tutor, replacement, now))).isEqualTo("FORBIDDEN");
        opportunity.update(learner, replacement, now);
        assertThat(opportunity.details()).isEqualTo(replacement);
        assertThat(opportunity.updatedAt()).isEqualTo(now);

        opportunity.close(now);
        assertThat(codeOf(() -> opportunity.update(learner, details(null, null, Set.of()), now)))
                .isEqualTo("INVALID_STATE");
    }

    @Test
    void offersOnlyOnOpenRequestsAndNotOnYourOwn() {
        TutoringOpportunity opportunity = open();

        assertThat(codeOf(() -> TutorOffer.submit(UUID.randomUUID(), opportunity, learner, null, now)))
                .isEqualTo("FORBIDDEN");
        opportunity.close(now);
        assertThat(codeOf(() -> TutorOffer.submit(UUID.randomUUID(), opportunity, tutor, null, now)))
                .isEqualTo("INVALID_STATE");
    }

    @Test
    void offerLeavesPendingOnlyOnce() {
        TutorOffer offer = TutorOffer.submit(UUID.randomUUID(), open(), tutor, "  Hi  ", now);
        assertThat(offer.message()).isEqualTo("Hi");

        offer.accept(now);
        assertThat(offer.status()).isEqualTo(TutorOffer.Status.ACCEPTED);
        assertThat(codeOf(() -> offer.reject(now))).isEqualTo("INVALID_STATE");
    }
}
