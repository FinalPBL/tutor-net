package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository.ProjectionState;
import com.tutornet.socialgraph.domain.SocialPair;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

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
    public void apply(UUID eventId, String eventType, UUID firstUserId, UUID secondUserId) {
        boolean follow =
                switch (eventType) {
                    case "social-graph.follow.created.v1", "social-graph.follow.deleted.v1" -> true;
                    case "social-graph.connection.created.v1", "social-graph.connection.deleted.v1" -> false;
                    default -> throw new IllegalArgumentException("Unsupported social graph event type: " + eventType);
                };

        SocialPair pair = SocialPair.between(firstUserId, secondUserId);
        if (follow) {
            ProjectionState state = relationships.followProjectionState(firstUserId, secondUserId);
            projection.applyFollow(firstUserId, secondUserId, state.exists(), state.revision());
        } else {
            ProjectionState state = relationships.connectionProjectionState(pair);
            projection.applyConnection(pair.userAId(), pair.userBId(), state.exists(), state.revision());
        }
    }
}
