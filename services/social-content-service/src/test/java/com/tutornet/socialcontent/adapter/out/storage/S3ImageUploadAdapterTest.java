package com.tutornet.socialcontent.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.socialcontent.platform.id.IdGenerator;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

class S3ImageUploadAdapterTest {
    private static final UUID OBJECT_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Test
    void disabledStorageReturnsServiceUnavailable() {
        var adapter = new S3ImageUploadAdapter(provider(null), provider(null), properties(false), generator());

        assertThatThrownBy(() -> adapter.createUploadUrl(OBJECT_ID, "image/png", 512))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void configuredStorageCreatesPutUrlWithScopedObjectKey() throws Exception {
        S3Client client = mock(S3Client.class);
        S3Presigner presigner = mock(S3Presigner.class);
        PresignedPutObjectRequest signed = mock(PresignedPutObjectRequest.class);
        when(client.headBucket(any(HeadBucketRequest.class)))
                .thenReturn(HeadBucketResponse.builder().build());
        when(presigner.presignPutObject(any(PutObjectPresignRequest.class))).thenReturn(signed);
        when(signed.url())
                .thenReturn(URI.create("https://s3.example/upload?signature=redacted")
                        .toURL());
        var adapter = new S3ImageUploadAdapter(provider(client), provider(presigner), properties(true), generator());

        var upload = adapter.createUploadUrl(OBJECT_ID, "image/png", 512);

        assertThat(upload.objectKey()).isEqualTo("social-content/" + OBJECT_ID + "/" + OBJECT_ID + "/image");
        assertThat(upload.url()).startsWith("https://s3.example/upload");
        assertThat(upload.contentType()).isEqualTo("image/png");
        assertThat(upload.expiresIn()).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void storedImageCreatesReadUrlAfterMetadataValidation() throws Exception {
        S3Client client = mock(S3Client.class);
        S3Presigner presigner = mock(S3Presigner.class);
        PresignedGetObjectRequest signed = mock(PresignedGetObjectRequest.class);
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder()
                        .contentLength(512L)
                        .contentType("image/png")
                        .build());
        when(presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(signed);
        when(signed.url())
                .thenReturn(
                        URI.create("https://s3.example/read?signature=redacted").toURL());
        var adapter = new S3ImageUploadAdapter(provider(client), provider(presigner), properties(true), generator());

        assertThat(adapter.createReadUrl("social-content/" + OBJECT_ID + "/" + OBJECT_ID + "/image"))
                .startsWith("https://s3.example/read");
    }

    @Test
    void storageFailureDoesNotReturnAnUploadUrl() {
        S3Client client = mock(S3Client.class);
        when(client.headBucket(any(HeadBucketRequest.class)))
                .thenThrow(new IllegalStateException("storage unavailable"));
        var adapter = new S3ImageUploadAdapter(
                provider(client), provider(mock(S3Presigner.class)), properties(true), generator());

        assertThatThrownBy(() -> adapter.createUploadUrl(OBJECT_ID, "image/png", 512))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void missingStoredLengthIsRejectedAsInvalidImage() {
        S3Client client = mock(S3Client.class);
        when(client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(
                        HeadObjectResponse.builder().contentType("image/png").build());
        var adapter = new S3ImageUploadAdapter(
                provider(client), provider(mock(S3Presigner.class)), properties(true), generator());

        assertThatThrownBy(() -> adapter.requireStoredImage("social-content/" + OBJECT_ID + "/image"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(error -> ((ResponseStatusException) error).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock();
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private S3StorageProperties properties(boolean enabled) {
        return new S3StorageProperties(
                enabled,
                "social-content",
                "us-east-1",
                Duration.ofMinutes(10),
                1024 * 1024,
                List.of("image/png", "image/jpeg", "image/webp"));
    }

    private IdGenerator generator() {
        return () -> OBJECT_ID;
    }
}
