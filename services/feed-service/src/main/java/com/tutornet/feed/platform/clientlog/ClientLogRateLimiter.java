package com.tutornet.feed.platform.clientlog;

public interface ClientLogRateLimiter {
    boolean tryAcquire(String clientIp, String actorId);
}
