package com.tutornet.socialcontent.platform.cache;

import java.time.Duration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

@Configuration(proxyBeanMethods = false)
@EnableCaching
@ConditionalOnProperty(prefix = "platform.cache", name = "enabled", havingValue = "true")
public class CacheConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "platform.cache", name = "type", havingValue = "redis", matchIfMissing = true)
    RedisCacheConfiguration platformRedisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(5))
                .disableCachingNullValues();
    }
}
