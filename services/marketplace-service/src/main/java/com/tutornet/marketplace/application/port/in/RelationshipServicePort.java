package com.tutornet.marketplace.application.port.in;

import com.tutornet.marketplace.domain.LearningRelationship;
import java.util.List;
import java.util.UUID;

public interface RelationshipServicePort {

    List<LearningRelationship> listMine(UUID userId, int page, int size);

    /**
     * Whether two users may chat through the tutoring flow: a learning relationship exists, or one has a
     * pending/accepted offer on the other's request. The caller must be one of the two users.
     */
    boolean canChat(UUID callerUserId, UUID userA, UUID userB);
}
