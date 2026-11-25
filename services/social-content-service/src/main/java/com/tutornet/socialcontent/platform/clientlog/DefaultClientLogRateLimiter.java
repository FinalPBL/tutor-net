package com.tutornet.socialcontent.platform.clientlog;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@ConditionalOnProperty(prefix = "platform.observability.client-logging", name = "enabled", havingValue = "true")
@Component
public class DefaultClientLogRateLimiter implements ClientLogRateLimiter {
    private final int limitPerMinute;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();
    private static final int MAX_ENTRIES = 1000;

    public DefaultClientLogRateLimiter(
            @Value("${platform.observability.client-logging.rate-limit-per-minute:100}") int limitPerMinute) {
        this.limitPerMinute = limitPerMinute;
    }

    @Override
    public boolean tryAcquire(String clientIp, String actorId) {
        if (limitPerMinute <= 0) {
            return true;
        }

        String key = resolveKey(clientIp, actorId);
        long currentWindow = Instant.now().getEpochSecond() / 60;

        if (counters.size() > MAX_ENTRIES) {
            counters.entrySet().removeIf(e -> e.getValue().windowSecond < currentWindow);
        }

        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || existing.windowSecond < currentWindow) {
                return new WindowCounter(currentWindow, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });

        return counter.count.get() <= limitPerMinute;
    }

    private String resolveKey(String clientIp, String actorId) {
        if (actorId != null && !actorId.isBlank()) {
            return "actor:" + actorId;
        }
        if (clientIp != null && !clientIp.isBlank()) {
            return "ip:" + clientIp;
        }
        return "anonymous";
    }

    private static final class WindowCounter {
        final long windowSecond;
        final AtomicInteger count;

        WindowCounter(long windowSecond, AtomicInteger count) {
            this.windowSecond = windowSecond;
            this.count = count;
        }
    }
}
