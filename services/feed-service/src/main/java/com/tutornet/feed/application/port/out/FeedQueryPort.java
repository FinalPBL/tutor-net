package com.tutornet.feed.application.port.out;

import com.tutornet.feed.application.port.in.FeedItemView;
import com.tutornet.feed.domain.FeedCursor;
import com.tutornet.feed.domain.FeedItemType;
import java.util.List;
import java.util.UUID;

public interface FeedQueryPort {
    List<FeedItemView> findVisibleItems(UUID viewerUserId, FeedItemType itemType, FeedCursor cursor, int limit);
}
