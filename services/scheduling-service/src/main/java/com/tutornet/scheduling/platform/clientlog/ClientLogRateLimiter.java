package com.tutornet.scheduling.platform.clientlog;

public interface ClientLogRateLimiter {
    boolean tryAcquire(String clientIp, String actorId);
}
