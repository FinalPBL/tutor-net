package com.tutornet.marketplace.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TimePreference;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

class OpportunityServiceValidationTest {
    @Test
    void validatesSubjectAndGradeBeforeSavingAnOpportunity() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        DomainException invalid = DomainException.invalid("skill", "Subject or grade is not active");
        doThrow(invalid).when(skill).validate(any(), any());
        OpportunityService service = service(opportunities, skill);

        assertThatThrownBy(() -> service.create(UUID.randomUUID(), details())).isSameAs(invalid);
        verify(skill).validate(any(), any());
        verifyNoInteractions(opportunities);
    }

    @Test
    void savesOnlyAfterSkillValidationSucceeds() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        OpportunityService service = service(opportunities, skill);

        service.create(UUID.randomUUID(), details());

        var order = inOrder(skill, opportunities);
        order.verify(skill).validate(any(), any());
        order.verify(opportunities).save(any());
    }

    @Test
    void invalidUpdateDoesNotMutateOrSaveAfterOwnershipCheck() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        OpportunityDetails original = details();
        var opportunity = TutoringOpportunity.open(id, owner, original, NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));
        DomainException invalid = DomainException.invalid("skill", "Subject or grade is not active");
        doThrow(invalid).when(skill).validate(any(), any());

        assertThatThrownBy(() -> service(opportunities, skill).update(owner, id, details()))
                .isSameAs(invalid);

        assertThat(opportunity.details()).isSameAs(original);
        verify(opportunities, never()).save(any());
        verify(opportunities, never()).findByIdForUpdate(any()); // the row is never locked for a failed check
        verify(skill).validate(any(), any());
    }

    @Test
    void unauthorizedUpdateDoesNotCallSkillValidation() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var opportunity = TutoringOpportunity.open(id, owner, details(), NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));

        assertThatThrownBy(() -> service(opportunities, skill).update(UUID.randomUUID(), id, details()))
                .extracting("code")
                .isEqualTo("FORBIDDEN");
        verifyNoInteractions(skill);
        verify(opportunities, never()).save(any());
    }

    @Test
    void skillIsCalledOutsideAnyTransactionOnCreateAndUpdate() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        RecordingTx tx = new RecordingTx();
        doAnswer(call -> {
                    assertThat(tx.active)
                            .as("transaction open during the Skill call")
                            .isFalse();
                    return null;
                })
                .when(skill)
                .validate(any(), any());
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var opportunity = TutoringOpportunity.open(id, owner, details(), NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));
        when(opportunities.findByIdForUpdate(id)).thenReturn(Optional.of(opportunity));
        OpportunityService service = service(opportunities, skill, tx);

        service.create(owner, details());
        service.update(owner, id, details());

        verify(skill, times(2)).validate(any(), any());
        var order = inOrder(opportunities, skill);
        order.verify(opportunities).findById(id);
        order.verify(skill).validate(any(), any());
        order.verify(opportunities).findByIdForUpdate(id); // lock only after Skill answered
        order.verify(opportunities).save(opportunity);
    }

    @Test
    void updateRechecksStateUnderTheLockAfterSkillValidation() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var whenChecked = TutoringOpportunity.open(id, owner, details(), NOW);
        var whenLocked = TutoringOpportunity.open(id, owner, details(), NOW);
        whenLocked.cancel(owner, NOW); // cancelled by another request while Skill was answering
        when(opportunities.findById(id)).thenReturn(Optional.of(whenChecked));
        when(opportunities.findByIdForUpdate(id)).thenReturn(Optional.of(whenLocked));

        assertThatThrownBy(() -> service(opportunities, skill).update(owner, id, details()))
                .extracting("code")
                .isEqualTo("INVALID_STATE");
        verify(opportunities, never()).save(any());
    }

    // ---- expectedStartDate must not be in the past (Vietnam calendar day) ----

    @Test
    void createRejectsAPastStartDateBeforeCallingSkill() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);

        assertThatThrownBy(() -> service(opportunities, skill)
                        .create(UUID.randomUUID(), startingOn(LocalDate.parse("2026-11-11"))))
                .extracting("field")
                .isEqualTo("expectedStartDate");
        verifyNoInteractions(skill, opportunities);
    }

    @Test
    void createAcceptsTodayInVietnamEvenWhenUtcIsStillYesterday() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        // 2026-11-11T20:00Z is already 2026-11-12 03:00 in Vietnam.
        OpportunityService service = new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(Instant.parse("2026-11-11T20:00:00Z"), ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                mock(ActiveSubjectGradeValidationPort.class),
                TransactionOperations.withoutTransaction());

        service.create(UUID.randomUUID(), startingOn(LocalDate.parse("2026-11-12")));

        verify(opportunities).save(any());
    }

    @Test
    void updateKeepsAnUnchangedStartDateEvenWhenItIsNowPast() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        LocalDate stored = LocalDate.parse("2026-11-01"); // chosen earlier, in the past by now
        var opportunity = TutoringOpportunity.open(id, owner, startingOn(stored), NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));
        when(opportunities.findByIdForUpdate(id)).thenReturn(Optional.of(opportunity));

        service(opportunities, mock(ActiveSubjectGradeValidationPort.class)).update(owner, id, startingOn(stored));

        verify(opportunities).save(opportunity);
    }

    @Test
    void updateRejectsANewlyChosenPastStartDateWithoutLocking() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var opportunity = TutoringOpportunity.open(id, owner, details(), NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));

        assertThatThrownBy(() -> service(opportunities, mock(ActiveSubjectGradeValidationPort.class))
                        .update(owner, id, startingOn(LocalDate.parse("2026-11-01"))))
                .extracting("field")
                .isEqualTo("expectedStartDate");
        verify(opportunities, never()).findByIdForUpdate(any());
        verify(opportunities, never()).save(any());
    }

    // ---- create/update rules apply to what is submitted, not to what is stored ----

    @Test
    void createRejectsOfflineWithoutProvinceBeforeCallingSkill() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);

        assertThatThrownBy(() -> service(opportunities, skill).create(UUID.randomUUID(), offlineWithoutProvince()))
                .extracting("field")
                .isEqualTo("province");
        verifyNoInteractions(skill, opportunities);
    }

    @Test
    void updateOfAnOldOfflineRequestStillNeedsAProvince() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        // Stored before the rule existed: loads fine.
        var opportunity = TutoringOpportunity.open(id, owner, offlineWithoutProvince(), NOW);
        when(opportunities.findById(id)).thenReturn(Optional.of(opportunity));

        assertThatThrownBy(() -> service(opportunities, mock(ActiveSubjectGradeValidationPort.class))
                        .update(owner, id, offlineWithoutProvince()))
                .extracting("field")
                .isEqualTo("province");
        verify(opportunities, never()).save(any());
    }

    private static OpportunityDetails offlineWithoutProvince() {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Math",
                null,
                OpportunityDetails.TeachingMode.OFFLINE,
                null,
                null,
                null,
                1,
                null,
                null,
                null,
                false,
                null,
                Set.<TimePreference>of());
    }

    private static OpportunityDetails startingOn(LocalDate date) {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Math",
                "Algebra",
                OpportunityDetails.TeachingMode.ONLINE,
                null,
                null,
                "Meet",
                1,
                null,
                null,
                null,
                false,
                date,
                Set.<TimePreference>of());
    }

    private static final Instant NOW = Instant.parse("2026-11-12T00:00:00Z");

    /** Runs the callback directly and records whether a "transaction" is in progress. */
    private static final class RecordingTx implements TransactionOperations {
        boolean active;

        @Override
        public <T> T execute(TransactionCallback<T> action) {
            active = true;
            try {
                return action.doInTransaction(new SimpleTransactionStatus());
            } finally {
                active = false;
            }
        }
    }

    private static OpportunityService service(
            OpportunityRepositoryPort opportunities, ActiveSubjectGradeValidationPort skill) {
        return service(opportunities, skill, TransactionOperations.withoutTransaction());
    }

    private static OpportunityService service(
            OpportunityRepositoryPort opportunities, ActiveSubjectGradeValidationPort skill, TransactionOperations tx) {
        return new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(NOW, ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                skill,
                tx);
    }

    private static OpportunityDetails details() {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Math",
                "Algebra",
                OpportunityDetails.TeachingMode.ONLINE,
                null,
                null,
                "Meet",
                1,
                null,
                null,
                null,
                false,
                null,
                Set.<TimePreference>of());
    }
}
