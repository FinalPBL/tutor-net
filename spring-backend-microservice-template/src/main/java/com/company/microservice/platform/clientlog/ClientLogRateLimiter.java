package com.company.microservice.platform.clientlog;

public interface ClientLogRateLimiter {
    boolean tryAcquire(String clientIp, String actorId);
}
