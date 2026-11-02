package com.tutornet.socialcontent.platform.storage;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("social-content.storage")
public record MinioStorageProperties(
        URI endpoint, String region, String bucket, String accessKey, String secretKey, Duration presignTtl) {}
