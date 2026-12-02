package com.tutornet.feed.application.port.out;

import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.domain.FeedProjection;
import com.tutornet.feed.domain.FeedVisibility;
import java.time.Instant;
import java.util.UUID;

public interface FeedProjectionPort {
    void upsertItem(FeedProjection projection);

    void updateItemVisibility(
            FeedItemType itemType,
            UUID sourceId,
            String sourceStatus,
            FeedVisibility visibility,
            Instant sourceUpdatedAt);

    void upsertFollowing(UUID followerUserId, UUID followedUserId, Instant followedAt, Long sourceVersion);

    void deleteFollowing(UUID followerUserId, UUID followedUserId);

    boolean hasAuthorSnapshot(UUID authorUserId);

    void updateAuthorSnapshot(UUID authorUserId, String displayName, String avatarUrl, Instant sourceUpdatedAt);

    void updateTaxonomyLabel(FeedItemType itemType, UUID taxonomyId, String labelField, String name);
}
