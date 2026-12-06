package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.domain.SocialPair;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class ApplySocialGraphProjectionUseCase implements ApplySocialGraphProjectionPort {
    private final SocialGraphProjectionRepository projection;
    private final SocialGraphRepository relationships;

    public ApplySocialGraphProjectionUseCase(
            SocialGraphProjectionRepository projection, SocialGraphRepository relationships) {
        this.projection = projection;
        this.relationships = relationships;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(UUID eventId, String eventType, UUID firstUserId, UUID secondUserId) {
        boolean follow =
                switch (eventType) {
                    case "social-graph.follow.created.v1", "social-graph.follow.deleted.v1" -> true;
                    case "social-graph.connection.created.v1", "social-graph.connection.deleted.v1" -> false;
                    default -> throw new IllegalArgumentException("Unsupported social graph event type: " + eventType);
                };

        SocialPair pair = SocialPair.between(firstUserId, secondUserId);
        // Hold the same pair lock as follow commands through the Neo4j write.
        relationships.lockPair(pair);
        if (follow) {
            projection.applyFollow(firstUserId, secondUserId, relationships.existsFollow(firstUserId, secondUserId));
        } else {
            projection.applyConnection(pair.userAId(), pair.userBId(), relationships.existsConnection(pair));
        }
    }
}
