package com.tutornet.socialcontent.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class S3StorageConfigurationTest {
    @Test
    void enabledStorageRequiresExplicitRegion() {
        var properties =
                new S3StorageProperties(true, "social-content", "", Duration.ofMinutes(10), 1024, List.of("image/png"));

        assertThatThrownBy(() -> new S3StorageConfiguration().s3Client(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("S3 region is required when enabled");
    }
}
