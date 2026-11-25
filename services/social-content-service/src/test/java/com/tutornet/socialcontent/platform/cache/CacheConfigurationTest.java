package com.tutornet.socialcontent.platform.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

class CacheConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CacheAutoConfiguration.class, CacheConfiguration.class));

    @Test
    void testCacheDisabledByDefault() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(CacheConfiguration.class);
            assertThat(context).doesNotHaveBean(RedisCacheConfiguration.class);
        });
    }

    @Test
    void testCacheDisabledExplicitly() {
        contextRunner.withPropertyValues("platform.cache.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(CacheConfiguration.class);
            assertThat(context).doesNotHaveBean(RedisCacheConfiguration.class);
        });
    }

    @Test
    void testCacheTypeNone() {
        contextRunner
                .withPropertyValues("platform.cache.enabled=true", "platform.cache.type=none", "spring.cache.type=none")
                .run(context -> {
                    assertThat(context).hasSingleBean(CacheConfiguration.class);
                    assertThat(context).doesNotHaveBean(RedisCacheConfiguration.class);
                    assertThat(context).hasSingleBean(CacheManager.class);
                    assertThat(context.getBean(CacheManager.class)).isInstanceOf(NoOpCacheManager.class);
                });
    }

    @Test
    void testCacheTypeCaffeine() {
        contextRunner
                .withPropertyValues(
                        "platform.cache.enabled=true", "platform.cache.type=caffeine", "spring.cache.type=caffeine")
                .run(context -> {
                    assertThat(context).hasSingleBean(CacheConfiguration.class);
                    assertThat(context).doesNotHaveBean(RedisCacheConfiguration.class);
                    assertThat(context).hasSingleBean(CacheManager.class);
                    assertThat(context.getBean(CacheManager.class)).isInstanceOf(CaffeineCacheManager.class);
                });
    }

    @Test
    void testCacheTypeRedisAndNullCachingRules() {
        contextRunner
                .withPropertyValues("platform.cache.enabled=true", "platform.cache.type=redis")
                .run(context -> {
                    assertThat(context).hasSingleBean(CacheConfiguration.class);
                    assertThat(context).hasSingleBean(RedisCacheConfiguration.class);

                    RedisCacheConfiguration redisConfig = context.getBean(RedisCacheConfiguration.class);
                    assertThat(redisConfig.getAllowCacheNullValues()).isFalse();
                    assertThat(redisConfig.getTtlFunction().getTimeToLive(null, null))
                            .isEqualTo(Duration.ofMinutes(5));
                });
    }
}
