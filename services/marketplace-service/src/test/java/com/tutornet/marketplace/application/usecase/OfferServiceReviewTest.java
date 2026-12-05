package com.tutornet.marketplace.application.usecase;

import static org.mockito.Mockito.*;

import com.tutornet.marketplace.application.port.out.*;
import com.tutornet.marketplace.domain.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class OfferServiceReviewTest {
    @Test
    void acceptancePersistsClosedOpportunityAndPublishesItsSnapshot() {
        UUID learner = UUID.randomUUID(), opportunityId = UUID.randomUUID(), offerId = UUID.randomUUID();
        var opportunity = TutoringOpportunity.open(opportunityId, learner,
                new OpportunityDetails(UUID.randomUUID(), UUID.randomUUID(), "Math", "Help",
                        OpportunityDetails.TeachingMode.ONLINE, null, null, null, null, null,
                        null, null, false, null, java.util.Set.of()), Instant.EPOCH);
        var offer = TutorOffer.submit(offerId, opportunity, UUID.randomUUID(), "help", Instant.EPOCH);
        var opportunities = mock(OpportunityRepositoryPort.class);
        var offers = mock(OfferRepositoryPort.class);
        var events = mock(MarketplaceEvents.class);
        var relationships = mock(RelationshipRepositoryPort.class);
        when(opportunities.findByIdForUpdate(opportunityId)).thenReturn(Optional.of(opportunity));
        when(offers.findOpportunityIdOf(offerId)).thenReturn(Optional.of(opportunityId));
        when(offers.findByOpportunity(opportunityId)).thenReturn(List.of(offer));
        when(relationships.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var service = new OfferService(opportunities, offers, relationships, events,
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), (Supplier<UUID>) UUID::randomUUID);

        service.accept(learner, offerId);

        verify(events).opportunitySnapshot(opportunity);
        verify(opportunities).save(opportunity);
    }
}
