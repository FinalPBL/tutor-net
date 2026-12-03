package com.tutornet.socialcontent.adapter.out.storage;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("social-content.storage")
public record MinioStorageProperties(
        boolean enabled,
        String endpoint,
        String bucket,
        String accessKey,
        String secretKey,
        Duration presignDuration,
        long maxUploadBytes,
        List<String> allowedContentTypes) {
    public MinioStorageProperties {
        if (presignDuration == null) presignDuration = Duration.ofMinutes(10);
        if (maxUploadBytes <= 0) maxUploadBytes = 10L * 1024 * 1024;
        if (allowedContentTypes == null || allowedContentTypes.isEmpty())
            allowedContentTypes = List.of("image/jpeg", "image/png", "image/webp");
        else allowedContentTypes = List.copyOf(allowedContentTypes);
    }
}
