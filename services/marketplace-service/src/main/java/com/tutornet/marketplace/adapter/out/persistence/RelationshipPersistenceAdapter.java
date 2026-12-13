package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.adapter.out.persistence.entity.RelationshipJpaEntity;
import com.tutornet.marketplace.adapter.out.persistence.repository.RelationshipSpringDataRepository;
import com.tutornet.marketplace.application.port.out.RelationshipRepositoryPort;
import com.tutornet.marketplace.domain.LearningRelationship;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class RelationshipPersistenceAdapter implements RelationshipRepositoryPort {

    private final RelationshipSpringDataRepository repository;

    public RelationshipPersistenceAdapter(RelationshipSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public LearningRelationship save(LearningRelationship r) {
        repository.saveAndFlush(new RelationshipJpaEntity(
                r.id(), r.opportunityId(), r.learnerUserId(), r.tutorUserId(), r.acceptedOfferId(), r.createdAt()));
        return r;
    }

    @Override
    public List<LearningRelationship> findByUser(UUID userId, int page, int size) {
        return repository
                .findByLearnerUserIdOrTutorUserIdOrderByCreatedAtDescIdDesc(userId, userId, PageRequest.of(page, size))
                .stream()
                .map(e -> new LearningRelationship(
                        e.id, e.opportunityId, e.learnerUserId, e.tutorUserId, e.acceptedOfferId, e.createdAt))
                .toList();
    }

    @Override
    public boolean existsBetween(UUID userA, UUID userB) {
        return repository.existsBetween(userA, userB);
    }
}
