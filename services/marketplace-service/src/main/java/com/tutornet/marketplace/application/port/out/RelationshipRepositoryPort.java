package com.tutornet.marketplace.application.port.out;

import com.tutornet.marketplace.domain.LearningRelationship;
import java.util.List;
import java.util.UUID;

public interface RelationshipRepositoryPort {

    LearningRelationship save(LearningRelationship relationship);

    /** Relationships where the user is the learner or the tutor, newest first. */
    List<LearningRelationship> findByUser(UUID userId, int page, int size);

    boolean existsBetween(UUID userA, UUID userB);
}
