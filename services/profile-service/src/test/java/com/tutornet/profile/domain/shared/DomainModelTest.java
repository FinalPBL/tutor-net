package com.tutornet.profile.domain.shared;

import static org.assertj.core.api.Assertions.*;

import com.tutornet.profile.domain.certificate.Certificate;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.profile.Profile.*;
import com.tutornet.profile.domain.profile.Visibility;
import com.tutornet.profile.domain.shared.Values.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

class DomainModelTest {
    final Instant now = Instant.parse("2026-09-09T00:00:00Z");

    Profile tutor() {
        var p = Profile.provision(UUID.randomUUID(), UUID.randomUUID(), "Name", now, UUID::randomUUID);
        p.tutor(0, TeachingMode.ONLINE, now);
        return p;
    }

    @Test
    void valuesRejectInvalidBoundaries() {
        assertThat(new ExperienceYears(0).value()).isZero();
        assertThatThrownBy(() -> new ExperienceYears(-1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new FullName(null)).isInstanceOf(DomainException.class);
        assertThat(new FullName(" A ").value()).isEqualTo("A");
        assertThatThrownBy(() -> new FullName("x".repeat(151))).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new YearRange(2025, 2024)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new DateRange(LocalDate.of(2025, 1, 1), LocalDate.of(2024, 1, 1)))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void moneyEnforcesSqlPrecisionAndPositiveAmount() {
        assertThat(new VndAmount(new BigDecimal("9999999999.99")).value()).isPositive();
        for (String value : List.of("0", "-1", "0.001", "10000000000"))
            assertThatThrownBy(() -> new VndAmount(new BigDecimal(value))).isInstanceOf(DomainException.class);
    }

    @Test
    void nameChangeResetsTutorButBiographyDoesNot() {
        var p = tutor();
        p.decide(VerificationStatus.VERIFIED, now);
        p.biography("bio");
        p.rename("Name", now);
        assertThat(p.snapshot().tutor().verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        p.rename("Other", now);
        assertThat(p.snapshot().tutor().verificationStatus()).isEqualTo(VerificationStatus.PENDING);
    }

    @Test
    void visibilityRestoresAfterRequiredFieldReturns() {
        var p = tutor();
        p.tutor(null, TeachingMode.ONLINE, now);
        assertThat(Visibility.tutor(
                                p.snapshot().fullName(), p.snapshot().tutor().experienceYears(), true)
                        .visibility())
                .isEqualTo("HIDDEN");
        p.tutor(0, TeachingMode.ONLINE, now);
        assertThat(Visibility.tutor(
                                p.snapshot().fullName(), p.snapshot().tutor().experienceYears(), true)
                        .visibility())
                .isEqualTo("PUBLIC");
    }

    @Test
    void verificationTransitionsAreGuarded() {
        var p = tutor();
        assertThatThrownBy(() -> p.resubmit(now)).isInstanceOf(DomainException.class);
        p.decide(VerificationStatus.REJECTED, now);
        assertThatThrownBy(() -> p.decide(VerificationStatus.VERIFIED, now)).isInstanceOf(DomainException.class);
        p.resubmit(now);
        p.decide(VerificationStatus.VERIFIED, now);
        assertThat(p.snapshot().tutor().verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void verificationDecisionUpdatesProfileSnapshotTimestamp() {
        var p = Profile.restore(tutor().snapshot(), UUID::randomUUID);
        var decidedAt = now.plusSeconds(1);

        p.decide(VerificationStatus.VERIFIED, decidedAt);

        assertThat(p.events())
                .containsExactly(new ProfileChanged(
                        p.snapshot().userId(), ProfileChanged.Kind.PROFILE, "Name", null, decidedAt));
        assertThat(p.snapshot().updatedAt()).isEqualTo(decidedAt);
    }

    @Test
    void verificationResubmissionUpdatesProfileSnapshotTimestamp() {
        var rejected = tutor();
        rejected.decide(VerificationStatus.REJECTED, now);
        var p = Profile.restore(rejected.snapshot(), UUID::randomUUID);
        var submittedAt = now.plusSeconds(1);

        p.resubmit(submittedAt);

        assertThat(p.events())
                .containsExactly(new ProfileChanged(
                        p.snapshot().userId(), ProfileChanged.Kind.PROFILE, "Name", null, submittedAt));
        assertThat(p.snapshot().updatedAt()).isEqualTo(submittedAt);
    }

    @Test
    void rateUpdatesPreserveIdentityAndCreationTime() {
        var p = tutor();
        p.rate(BillingUnit.HOUR, new VndAmount(new BigDecimal("100")), now);
        var before = p.snapshot().rates().getFirst();
        p.rate(BillingUnit.HOUR, new VndAmount(new BigDecimal("200")), now.plusSeconds(1));
        assertThat(p.snapshot().rates()).hasSize(1);
        var after = p.snapshot().rates().getFirst();
        assertThat(after.id()).isEqualTo(before.id());
        assertThat(after.createdAt()).isEqualTo(before.createdAt());
        assertThatThrownBy(() -> p.snapshot().rates().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> p.removeRate("INVALID")).isInstanceOf(DomainException.class);
    }

    @Test
    void areasRetainExistingTimestampAndRejectDuplicates() {
        var p = tutor();
        var a = UUID.randomUUID();
        p.areas(List.of(a), now);
        p.areas(List.of(a, UUID.randomUUID()), now.plusSeconds(1));
        assertThat(p.snapshot().areas().getFirst().createdAt()).isEqualTo(now);
        assertThatThrownBy(() -> p.areas(List.of(a, a), now)).isInstanceOf(DomainException.class);
        assertThat(p.snapshot().areas()).hasSize(2);
    }

    @Test
    void certificateResetClearsReviewerAndDoesNotAffectTutor() {
        var p = tutor();
        p.decide(VerificationStatus.VERIFIED, now);
        var c = Certificate.create(
                UUID.randomUUID(), p.requireTutor().id(), "Certificate", null, new ObjectKey("profiles/file"), now);
        UUID actor = UUID.randomUUID();
        c.decide(VerificationStatus.REJECTED, actor, now);
        assertThat(c.snapshot().verifiedByUserId()).isEqualTo(actor);
        c.resubmit(now);
        assertThat(c.snapshot().verifiedAt()).isNull();
        c.decide(VerificationStatus.VERIFIED, actor, now);
        c.replace(new ObjectKey("profiles/new"), now.plusSeconds(1));
        assertThat(c.snapshot().verificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(c.snapshot().verifiedByUserId()).isNull();
        assertThat(p.snapshot().tutor().verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void childMutationResetsVerificationAndChecksOwnership() {
        var p = tutor();
        p.decide(VerificationStatus.VERIFIED, now);
        var e = new Education(UUID.randomUUID(), "University", null, null, new YearRange(null, null), null, now, now);
        p.education(e, now);
        assertThat(p.snapshot().tutor().verificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThatThrownBy(() -> p.removeEducation(UUID.randomUUID(), now)).isInstanceOf(DomainException.class);
        assertThat(p.snapshot().educations()).hasSize(1);
    }
}
