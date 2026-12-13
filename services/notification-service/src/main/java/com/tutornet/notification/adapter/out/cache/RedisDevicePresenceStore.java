package com.tutornet.notification.adapter.out.cache;

import com.tutornet.notification.application.port.out.DevicePresenceStore;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/** Redis-backed device sessions; expired view state stops suppressing pushes after one minute. */
@Repository
@ConditionalOnProperty(prefix = "notification.presence", name = "enabled", havingValue = "true")
public class RedisDevicePresenceStore implements DevicePresenceStore {
    private static final Duration SESSION_TTL = Duration.ofSeconds(60);
    private static final String UPDATE_LUA = """
            local expired = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            for _, session in ipairs(expired) do redis.call('HDEL', KEYS[2], session) end
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            if ARGV[2] == '' then
              redis.call('ZREM', KEYS[1], ARGV[3])
              redis.call('HDEL', KEYS[2], ARGV[3])
            else
              redis.call('ZADD', KEYS[1], ARGV[4], ARGV[3])
              redis.call('HSET', KEYS[2], ARGV[3], ARGV[2])
            end
            redis.call('PEXPIRE', KEYS[1], ARGV[5])
            redis.call('PEXPIRE', KEYS[2], ARGV[5])
            return 1
            """;
    private static final String IS_VIEWING_LUA = """
            local expired = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            for _, session in ipairs(expired) do redis.call('HDEL', KEYS[2], session) end
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
            local sessions = redis.call('ZRANGEBYSCORE', KEYS[1], ARGV[3], '+inf')
            for _, session in ipairs(sessions) do
              if redis.call('HGET', KEYS[2], session) == ARGV[2] then return 1 end
            end
            return 0
            """;
    private static final DefaultRedisScript<Long> UPDATE_SCRIPT = new DefaultRedisScript<>(UPDATE_LUA, Long.class);
    private static final DefaultRedisScript<Long> IS_VIEWING_SCRIPT =
            new DefaultRedisScript<>(IS_VIEWING_LUA, Long.class);

    private final StringRedisTemplate redis;

    public RedisDevicePresenceStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void update(UUID userId, UUID deviceId, UUID sessionId, UUID activeConversationId, Instant now) {
        String[] keys = keys(userId, deviceId);
        long nowMillis = now.toEpochMilli();
        long expiryMillis = now.plus(SESSION_TTL).toEpochMilli();
        redis.execute(
                UPDATE_SCRIPT,
                List.of(keys),
                Long.toString(nowMillis),
                activeConversationId == null ? "" : activeConversationId.toString(),
                sessionId.toString(),
                Long.toString(expiryMillis),
                Long.toString(SESSION_TTL.toMillis()));
    }

    @Override
    public boolean isViewing(UUID userId, UUID deviceId, UUID conversationId, Instant now) {
        String[] keys = keys(userId, deviceId);
        Long result = redis.execute(
                IS_VIEWING_SCRIPT,
                List.of(keys),
                Long.toString(now.toEpochMilli()),
                conversationId.toString(),
                Long.toString(now.toEpochMilli() + 1));
        return Long.valueOf(1L).equals(result);
    }

    private static String[] keys(UUID userId, UUID deviceId) {
        String prefix = "notification:presence:{" + userId + ":" + deviceId + "}";
        return new String[] {prefix + ":sessions", prefix + ":views"};
    }
}
