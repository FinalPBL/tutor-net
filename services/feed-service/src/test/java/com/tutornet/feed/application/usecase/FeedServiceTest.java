package com.tutornet.feed.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tutornet.feed.application.port.in.FeedEvent;
import com.tutornet.feed.application.port.out.FeedProjectionPort;
import com.tutornet.feed.application.port.out.FeedQueryPort;
import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.domain.FeedProjection;
import com.tutornet.feed.domain.FeedVisibility;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FeedServiceTest {
    @Test
    void taxonomyEventsUseOpportunityFeedItemType() {
        var projection = new CapturingProjectionPort();
        var service = new FeedService(
                (FeedQueryPort) (viewer, type, cursor, limit) -> java.util.List.of(),
                projection,
                java.util.Optional.empty());

        service.consume(new FeedEvent(
                UUID.randomUUID(),
                "skill.subject.updated",
                1,
                Instant.parse("2026-11-25T00:00:00Z"),
                Map.of("subjectId", UUID.randomUUID().toString(), "name", "Mathematics")));

        assertEquals(FeedItemType.TUTORING_OPPORTUNITY, projection.itemType);
    }

    private static final class CapturingProjectionPort implements FeedProjectionPort {
        private FeedItemType itemType;

        @Override
        public void upsertItem(FeedProjection projection) {}

        @Override
        public void updateItemVisibility(
                FeedItemType itemType,
                UUID sourceId,
                String sourceStatus,
                FeedVisibility visibility,
                Instant sourceUpdatedAt) {}

        @Override
        public void upsertFollowing(UUID followerUserId, UUID followedUserId, Instant followedAt, Long sourceVersion) {}

        @Override
        public void deleteFollowing(UUID followerUserId, UUID followedUserId) {}

        @Override
        public boolean hasAuthorSnapshot(UUID authorUserId) {
            return false;
        }

        @Override
        public void updateAuthorSnapshot(
                UUID authorUserId, String displayName, String avatarUrl, Instant sourceUpdatedAt) {}

        @Override
        public void updateTaxonomyLabel(FeedItemType itemType, UUID taxonomyId, String labelField, String name) {
            this.itemType = itemType;
        }
    }
}
