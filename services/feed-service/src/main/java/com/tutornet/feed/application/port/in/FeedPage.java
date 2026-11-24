package com.tutornet.feed.application.port.in;

import java.util.List;

public record FeedPage(List<FeedItemView> items, String nextCursor, boolean hasMore) {
    public FeedPage {
        items = List.copyOf(items);
    }
}
