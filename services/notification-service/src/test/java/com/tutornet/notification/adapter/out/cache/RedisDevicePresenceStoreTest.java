package com.tutornet.notification.adapter.out.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisDevicePresenceStoreTest {
    private static final Instant NOW = Instant.parse("2026-12-13T00:00:00Z");

    @Test
    void heartbeatUsesOwnerDeviceScopedAtomicExpiryAndPrunesStaleSessions() {
        var redis = org.mockito.Mockito.mock(StringRedisTemplate.class);
        var script = new AtomicReference<RedisScript<Long>>();
        var keys = new AtomicReference<List<String>>();
        var args = new AtomicReference<Object[]>();
        doAnswer(invocation -> {
                    Object[] arguments = invocation.getArguments();
                    script.set(invocation.getArgument(0));
                    keys.set(invocation.getArgument(1));
                    args.set(Arrays.copyOfRange(arguments, 2, arguments.length));
                    return 1L;
                })
                .when(redis)
                .execute(any(RedisScript.class), anyList(), any(Object[].class));
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();

        new RedisDevicePresenceStore(redis).update(user, device, session, conversation, NOW);

        assertThat(keys.get())
                .containsExactly(
                        "notification:presence:{" + user + ":" + device + "}:sessions",
                        "notification:presence:{" + user + ":" + device + "}:views");
        assertThat(args.get())
                .containsExactly(
                        Long.toString(NOW.toEpochMilli()),
                        conversation.toString(),
                        session.toString(),
                        Long.toString(NOW.plusSeconds(60).toEpochMilli()),
                        "60000");
        assertThat(script.get().getScriptAsString()).contains("ZREMRANGEBYSCORE", "ZADD", "PEXPIRE");
    }
}
