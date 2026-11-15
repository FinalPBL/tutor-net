package com.tutornet.socialcontent.adapter.out.storage;

import com.tutornet.socialcontent.application.port.out.ImageUploadPort;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class MinioImageUploadAdapter implements ImageUploadPort {
    private final MinioClient client;
    private final MinioStorageProperties properties;
    private final IdGenerator ids;

    public MinioImageUploadAdapter(
            org.springframework.beans.factory.ObjectProvider<MinioClient> clientProvider,
            MinioStorageProperties properties,
            IdGenerator ids) {
        this.client = clientProvider.getIfAvailable();
        this.properties = properties;
        this.ids = ids;
    }

    @Override
    public UploadUrl createUploadUrl(UUID ownerId, String contentType, long contentLength) {
        if (!properties.allowedContentTypes().contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported image content type");
        }
        if (contentLength <= 0 || contentLength > properties.maxUploadBytes()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image size is outside the configured limit");
        }
        if (client == null || !properties.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not configured");
        }
        try {
            if (!client.bucketExists(
                    BucketExistsArgs.builder().bucket(properties.bucket()).build())) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE, "Configured image bucket is unavailable");
            }
            String key = "social-content/" + ownerId + "/" + ids.nextId() + "/image";
            Duration expiry = properties.presignDuration();
            if (expiry.isNegative() || expiry.isZero() || expiry.compareTo(Duration.ofDays(7)) > 0) {
                throw new IllegalStateException("Presigned URL expiry must be between 1 second and 7 days");
            }
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.PUT)
                    .bucket(properties.bucket())
                    .object(key)
                    .expiry(Math.toIntExact(expiry.toSeconds()))
                    .extraHeaders(Map.of("Content-Type", contentType, "Content-Length", Long.toString(contentLength)))
                    .build());
            return new UploadUrl(key, url, contentType, expiry);
        } catch (Exception ex) {
            if (ex instanceof ResponseStatusException responseStatusException) throw responseStatusException;
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not create image upload URL", ex);
        }
    }
}
