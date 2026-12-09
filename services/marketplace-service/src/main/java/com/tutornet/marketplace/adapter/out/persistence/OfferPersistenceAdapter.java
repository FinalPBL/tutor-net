package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.adapter.out.persistence.entity.OfferJpaEntity;
import com.tutornet.marketplace.adapter.out.persistence.repository.OfferSpringDataRepository;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.domain.TutorOffer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class OfferPersistenceAdapter implements OfferRepositoryPort {

    private static final List<TutorOffer.Status> LIVE = List.of(TutorOffer.Status.PENDING, TutorOffer.Status.ACCEPTED);

    private final OfferSpringDataRepository repository;

    public OfferPersistenceAdapter(OfferSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public TutorOffer save(TutorOffer offer) {
        OfferJpaEntity existing = repository.findById(offer.id()).orElse(null);
        if (existing != null) {
            existing.status = offer.status();
            existing.updatedAt = offer.updatedAt();
            return offer;
        }
        OfferJpaEntity e = new OfferJpaEntity(offer.id());
        e.opportunityId = offer.opportunityId();
        e.tutorUserId = offer.tutorUserId();
        e.message = offer.message();
        e.status = offer.status();
        e.createdAt = offer.createdAt();
        e.updatedAt = offer.updatedAt();
        return toDomain(repository.saveAndFlush(e));
    }

    @Override
    public Optional<UUID> findOpportunityIdOf(UUID offerId) {
        return repository.findOpportunityIdOf(offerId);
    }

    @Override
    public List<TutorOffer> findByOpportunity(UUID opportunityId) {
        return repository.findByOpportunityIdOrderByCreatedAtAsc(opportunityId).stream()
                .map(OfferPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public List<TutorOffer> findByOpportunity(UUID opportunityId, int page, int size) {
        return repository
                .findByOpportunityIdOrderByCreatedAtAscIdAsc(opportunityId, PageRequest.of(page, size))
                .stream()
                .map(OfferPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public List<TutorOffer> findByTutor(UUID tutorUserId, int page, int size) {
        return repository.findByTutorUserIdOrderByCreatedAtDescIdDesc(tutorUserId, PageRequest.of(page, size)).stream()
                .map(OfferPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public boolean existsByOpportunityAndTutor(UUID opportunityId, UUID tutorUserId) {
        return repository.existsByOpportunityIdAndTutorUserId(opportunityId, tutorUserId);
    }

    @Override
    public boolean existsLiveOfferBetween(UUID userA, UUID userB) {
        return repository.existsOfferBetween(userA, userB, LIVE);
    }

    private static TutorOffer toDomain(OfferJpaEntity e) {
        return new TutorOffer(e.id, e.opportunityId, e.tutorUserId, e.message, e.status, e.createdAt, e.updatedAt);
    }
}
