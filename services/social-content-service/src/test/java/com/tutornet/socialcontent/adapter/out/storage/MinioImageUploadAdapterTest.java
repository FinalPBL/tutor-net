package com.tutornet.socialcontent.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.platform.id.IdGenerator;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MinioImageUploadAdapterTest {
    private static final UUID OBJECT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    void disabledStorageReturnsServiceUnavailable() {
        var adapter = new MinioImageUploadAdapter(provider(null), properties(false), generator());

        assertThatThrownBy(() -> adapter.createUploadUrl(OBJECT_ID, "image/png", 512))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void configuredStorageCreatesPutUrlWithScopedObjectKey() throws Exception {
        MinioClient client = mock(MinioClient.class);
        when(client.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(client.getPresignedObjectUrl(any())).thenReturn("https://minio.example/upload?signature=redacted");
        var adapter = new MinioImageUploadAdapter(provider(client), properties(true), generator());

        var upload = adapter.createUploadUrl(OBJECT_ID, "image/png", 512);

        assertThat(upload.objectKey()).isEqualTo("social-content/" + OBJECT_ID + "/" + OBJECT_ID + "/image");
        assertThat(upload.url()).startsWith("https://minio.example/upload");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.expiresIn()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void storageFailureDoesNotReturnAnUploadUrl() throws Exception {
        MinioClient client = mock(MinioClient.class);
        when(client.bucketExists(any(BucketExistsArgs.class)))
                .thenThrow(new IllegalStateException("storage unavailable"));
        var adapter = new MinioImageUploadAdapter(provider(client), properties(true), generator());

        assertThatThrownBy(() -> adapter.createUploadUrl(OBJECT_ID, "image/png", 512))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    private ObjectProvider<MinioClient> provider(MinioClient client) {
        ObjectProvider<MinioClient> provider = mock();
        when(provider.getIfAvailable()).thenReturn(client);
        return provider;
    }

    private MinioStorageProperties properties(boolean enabled) {
        return new MinioStorageProperties(
                enabled,
                "http://localhost:9000",
                "social-content",
                "local",
                "local-secret",
                Duration.ofMinutes(10),
                1024 * 1024,
                List.of("image/png", "image/jpeg", "image/webp"));
    }

    private IdGenerator generator() {
        return () -> OBJECT_ID;
    }
}
