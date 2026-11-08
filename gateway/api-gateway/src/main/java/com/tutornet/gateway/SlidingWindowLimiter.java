package com.tutornet.gateway;

import java.time.Duration;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
public class SlidingWindowLimiter {
  private final ReactiveStringRedisTemplate redis;
  private final DefaultRedisScript<List> script = new DefaultRedisScript<>();

  public record Decision(boolean allowed, long remaining, long reset, long retryAfter) {}

  public SlidingWindowLimiter(ReactiveStringRedisTemplate redis) {
    this.redis = redis;
    script.setLocation(new ClassPathResource("sliding-window.lua"));
    script.setResultType(List.class);
  }

  public Mono<Decision> check(String key, int limit, long windowMs) {
    return redis
        .execute(
            script,
            List.of(key),
            List.of(Long.toString(windowMs), Integer.toString(limit), UUID.randomUUID().toString()))
        .single()
        .timeout(Duration.ofMillis(900))
        .map(
            values -> {
              if (values.size() != 4) throw new IllegalStateException("Invalid limiter result");
              long allowed = ((Number) values.get(0)).longValue(),
                  remaining = ((Number) values.get(1)).longValue();
              long reset = ((Number) values.get(2)).longValue(),
                  retry = ((Number) values.get(3)).longValue();
              if (allowed < 0
                  || allowed > 1
                  || remaining < 0
                  || remaining >= limit
                  || reset < 1
                  || retry < 1) throw new IllegalStateException("Invalid limiter result");
              return new Decision(allowed == 1, remaining, reset, retry);
            });
  }
}
