package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class ApplySocialGraphProjectionUseCase implements ApplySocialGraphProjectionPort {
    private final SocialGraphProjectionRepository projection;

    public ApplySocialGraphProjectionUseCase(SocialGraphProjectionRepository projection) {
        this.projection = projection;
    }

    @Override
    public void apply(
            java.util.UUID eventId, String eventType, java.util.UUID firstUserId, java.util.UUID secondUserId) {
        switch (eventType) {
            case "social-graph.follow.created.v1" -> projection.applyFollow(firstUserId, secondUserId, true);
            case "social-graph.follow.deleted.v1" -> projection.applyFollow(firstUserId, secondUserId, false);
            case "social-graph.connection.created.v1" -> projection.applyConnection(firstUserId, secondUserId, true);
            case "social-graph.connection.deleted.v1" -> projection.applyConnection(firstUserId, secondUserId, false);
            default -> throw new IllegalArgumentException("Unsupported social graph event type: " + eventType);
        }
    }
}
