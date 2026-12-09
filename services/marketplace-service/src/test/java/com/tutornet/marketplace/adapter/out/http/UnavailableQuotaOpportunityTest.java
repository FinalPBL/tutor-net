package com.tutornet.marketplace.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.usecase.OpportunityService;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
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
