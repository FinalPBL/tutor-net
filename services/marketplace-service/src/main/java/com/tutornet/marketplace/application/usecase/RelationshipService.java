package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.application.port.in.RelationshipServicePort;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.RelationshipRepositoryPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.LearningRelationship;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelationshipService implements RelationshipServicePort {

    private final RelationshipRepositoryPort relationships;
    private final OfferRepositoryPort offers;

    public RelationshipService(RelationshipRepositoryPort relationships, OfferRepositoryPort offers) {
        this.relationships = relationships;
        this.offers = offers;
    }

    @Override
    @Transactional(readOnly = true)
    public List<LearningRelationship> listMine(UUID userId, int page, int size) {
        MarketplacePagination.validate(page, size);
        return relationships.findByUser(userId, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canChat(UUID callerUserId, UUID userA, UUID userB) {
        if (userA == null || userB == null) throw DomainException.invalid("userA", "userA and userB are required");
        // ponytail: user-token check; switch to a service credential when Messaging calls with one.
        if (!callerUserId.equals(userA) && !callerUserId.equals(userB)) {
            throw DomainException.forbidden("You can only check chat eligibility for yourself");
        }
        if (userA.equals(userB)) return false;
        return relationships.existsBetween(userA, userB) || offers.existsLiveOfferBetween(userA, userB);
    }
}
