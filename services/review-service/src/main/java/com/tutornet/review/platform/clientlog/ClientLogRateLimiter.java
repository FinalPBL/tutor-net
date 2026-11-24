package com.tutornet.review.platform.clientlog;

public interface ClientLogRateLimiter {
    boolean tryAcquire(String clientIp, String actorId);
}
