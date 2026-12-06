package com.tutornet.marketplace.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TimePreference;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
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
    void consumesSubscriptionQuotaBeforePersistingRequest() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        QuotaEntitlementPort quota = mock(QuotaEntitlementPort.class);
        UUID learner = UUID.randomUUID();

        new OpportunityService(
                        opportunities,
                        mock(OfferRepositoryPort.class),
                        mock(MarketplaceEvents.class),
                        Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                        (Supplier<UUID>) UUID::randomUUID,
                        skill,
                        quota,
                        QuotaCompensationRecovery.noOp(),
                        TransactionOperations.withoutTransaction())
                .create(learner, details());

        var order = inOrder(skill, quota, opportunities);
        order.verify(skill).validate(any(), any());
        order.verify(quota).consume(eq(learner), any(), eq("MARKETPLACE_REQUEST"), any());
        order.verify(opportunities).save(any());
    }

    @Test
    void recordsCompensationIdentityWhenLocalPersistenceFailsAfterRemoteConsume() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        QuotaEntitlementPort quota = mock(QuotaEntitlementPort.class);
        QuotaCompensationRecovery recovery = mock(QuotaCompensationRecovery.class);
        UUID learner = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        RuntimeException failure = new RuntimeException("local save failed");
        when(opportunities.save(any())).thenThrow(failure);

        OpportunityService service = new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                skill,
                quota,
                recovery,
                TransactionOperations.withoutTransaction());

        assertThatThrownBy(() -> service.create(learner, details(), requestId)).isSameAs(failure);
        verify(recovery).prepare(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), any());
        verify(recovery).markRemoteConsumed(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), any(), any());
        verify(recovery, never()).markCommitted(any(), any(), any(), any(), any(), any());
    }

    @Test
    void fencesIntentBeforeRemoteConsumeAndCommitsItAfterLocalSave() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        QuotaEntitlementPort quota = mock(QuotaEntitlementPort.class);
        QuotaCompensationRecovery recovery = mock(QuotaCompensationRecovery.class);
        UUID learner = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        OpportunityService service = new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                skill,
                quota,
                recovery,
                TransactionOperations.withoutTransaction());

        UUID attemptToken = UUID.randomUUID();
        when(recovery.prepare(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), any()))
                .thenReturn(attemptToken);

        service.create(learner, details(), requestId);

        var order = inOrder(recovery, quota, opportunities);
        order.verify(recovery).prepare(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), any());
        order.verify(quota).consume(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any());
        order.verify(recovery)
                .markRemoteConsumed(
                        eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), eq(attemptToken), any());
        order.verify(opportunities).save(any());
        order.verify(recovery)
                .markCommitted(eq(learner), eq(requestId), eq("MARKETPLACE_REQUEST"), any(), eq(attemptToken), any());
    }

    @Test
    void invalidUpdateDoesNotMutateOrSaveAfterOwnershipCheck() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        OpportunityDetails original = details();
        var opportunity = com.tutornet.marketplace.domain.TutoringOpportunity.open(
                id, owner, original, Instant.parse("2026-11-12T00:00:00Z"));
        when(opportunities.findByIdForUpdate(id)).thenReturn(java.util.Optional.of(opportunity));
        DomainException invalid = DomainException.invalid("skill", "Subject or grade is not active");
        doThrow(invalid).when(skill).validate(any(), any());

        assertThatThrownBy(() -> service(opportunities, skill).update(owner, id, details()))
                .isSameAs(invalid);

        assertThat(opportunity.details()).isSameAs(original);
        verify(opportunities, never()).save(any());
        verify(skill).validate(any(), any());
    }

    @Test
    void unauthorizedUpdateDoesNotCallSkillValidation() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        ActiveSubjectGradeValidationPort skill = mock(ActiveSubjectGradeValidationPort.class);
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        var opportunity = com.tutornet.marketplace.domain.TutoringOpportunity.open(
                id, owner, details(), Instant.parse("2026-11-12T00:00:00Z"));
        when(opportunities.findByIdForUpdate(id)).thenReturn(java.util.Optional.of(opportunity));

        assertThatThrownBy(() -> service(opportunities, skill).update(UUID.randomUUID(), id, details()))
                .extracting("code")
                .isEqualTo("FORBIDDEN");
        verifyNoInteractions(skill);
        verify(opportunities, never()).save(any());
    }

    private static OpportunityService service(
            OpportunityRepositoryPort opportunities, ActiveSubjectGradeValidationPort skill) {
        return new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                skill,
                QuotaEntitlementPort.noOp(),
                QuotaCompensationRecovery.noOp(),
                TransactionOperations.withoutTransaction());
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
