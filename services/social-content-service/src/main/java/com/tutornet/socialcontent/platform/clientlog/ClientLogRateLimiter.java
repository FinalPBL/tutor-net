package com.tutornet.socialcontent.platform.clientlog;

public interface ClientLogRateLimiter {
    boolean tryAcquire(String clientIp, String actorId);
}
