package com.tutornet.socialcontent.platform.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class MinioPresignerTest {
    @Test
    void createsDeterministicPresignedPutUrl() {
        var props = new MinioStorageProperties(
                URI.create("http://localhost:9000"),
                "us-east-1",
                "tutornet-media",
                "access",
                "secret",
                Duration.ofMinutes(10));
        var presigner = new MinioPresigner(props, Clock.fixed(Instant.parse("2026-11-01T00:00:00Z"), ZoneOffset.UTC));
        String url = presigner.presignPut("posts/user/image 1.png", "image/png");
        assertTrue(url.startsWith("http://localhost:9000/tutornet-media/posts/user/image%201.png?"));
        assertTrue(url.contains("X-Amz-Algorithm=AWS4-HMAC-SHA256"));
        assertTrue(url.contains("X-Amz-Expires=600"));
        assertTrue(url.matches(".*X-Amz-Signature=[a-f0-9]{64}$"));
    }

    @Test
    void rejectsTtlLongerThanSevenDays() {
        var props = new MinioStorageProperties(
                URI.create("http://localhost:9000"), "us-east-1", "bucket", "access", "secret", Duration.ofDays(8));
        var presigner = new MinioPresigner(props, Clock.systemUTC());
        assertThrows(IllegalStateException.class, () -> presigner.presignPut("key", "image/jpeg"));
    }
}
