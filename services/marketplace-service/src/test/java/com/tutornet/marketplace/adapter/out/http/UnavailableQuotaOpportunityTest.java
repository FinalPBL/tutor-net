package com.tutornet.marketplace.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.RelationshipRepositoryPort;
import com.tutornet.marketplace.application.usecase.OfferService;
import com.tutornet.marketplace.application.usecase.OpportunityService;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class UnavailableQuotaOpportunityTest {
    @Test
    void unavailableSubscriptionQuotaStopsCreateBeforePersistence() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        OpportunityService service = new OpportunityService(
                opportunities,
                mock(OfferRepositoryPort.class),
                mock(MarketplaceEvents.class),
                Clock.fixed(Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC),
                (Supplier<UUID>) UUID::randomUUID,
                mock(ActiveSubjectGradeValidationPort.class),
                new UnavailableQuotaEntitlementPort());

        assertThatThrownBy(() -> service.create(UUID.randomUUID(), details()))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo("DEPENDENCY_UNAVAILABLE");
        verify(opportunities, never()).save(any());
    }

    @Test
    void unavailableSubscriptionQuotaStopsOfferBeforePersistence() {
        OpportunityRepositoryPort opportunities = mock(OpportunityRepositoryPort.class);
        OfferRepositoryPort offers = mock(OfferRepositoryPort.class);
        MarketplaceEvents events = mock(MarketplaceEvents.class);
        QuotaCompensationRecovery recovery = mock(QuotaCompensationRecovery.class);
        UUID tutor = UUID.randomUUID();
        UUID opportunityId = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-12T00:00:00Z");
        UUID requestId = UUID.randomUUID();
        when(opportunities.findByIdForUpdate(opportunityId))
                .thenReturn(java.util.Optional.of(
                        TutoringOpportunity.open(opportunityId, UUID.randomUUID(), details(), now)));
        OfferService service = new OfferService(
                opportunities,
                offers,
                mock(RelationshipRepositoryPort.class),
                events,
                Clock.fixed(now, ZoneOffset.UTC),
                () -> requestId,
                new UnavailableQuotaEntitlementPort(),
                recovery);

        assertThatThrownBy(() -> service.submit(tutor, opportunityId, "Hello"))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo("DEPENDENCY_UNAVAILABLE");
        verify(offers, never()).save(any());
        verify(opportunities, never()).save(any());
        verify(recovery).recoverForUser(eq(tutor), eq(now));
        verify(recovery).prepare(eq(tutor), eq(requestId), eq("MARKETPLACE_OFFER"), eq(requestId), eq(now));
        verify(recovery, never()).markRemoteConsumed(any(), any(), any(), any(), any());
        verify(recovery, never()).markCommitted(any(), any(), any(), any(), any());
        verifyNoInteractions(events);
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
                Set.of());
    }
}
