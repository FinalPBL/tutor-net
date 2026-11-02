package com.tutornet.socialcontent.platform.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("platform.http-client")
public record HttpClientProperties(Duration connectTimeout, Duration readTimeout) {
    public HttpClientProperties {
        if (connectTimeout == null) connectTimeout = Duration.ofSeconds(2);
        if (readTimeout == null) readTimeout = Duration.ofSeconds(5);
    }
}
