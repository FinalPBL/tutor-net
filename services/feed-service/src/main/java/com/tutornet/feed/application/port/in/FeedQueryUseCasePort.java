package com.tutornet.feed.application.port.in;

import java.util.UUID;

public interface FeedQueryUseCasePort {
    FeedPage getFeed(UUID viewerUserId, FeedQuery query);
}
