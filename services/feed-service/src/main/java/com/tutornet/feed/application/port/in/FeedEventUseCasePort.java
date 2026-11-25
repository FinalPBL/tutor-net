package com.tutornet.feed.application.port.in;

public interface FeedEventUseCasePort {
    boolean supports(String eventType);

    void consume(FeedEvent event);
}
