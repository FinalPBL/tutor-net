package com.tutornet.socialcontent.adapter.out.storage;

import com.tutornet.socialcontent.application.port.out.ImageUploadPort;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
public class S3ImageUploadAdapter implements ImageUploadPort {
    private final S3Client client;
    private final S3Presigner presigner;
    private final S3StorageProperties properties;
    private final IdGenerator ids;

    public S3ImageUploadAdapter(
            ObjectProvider<S3Client> clientProvider,
            ObjectProvider<S3Presigner> presignerProvider,
            S3StorageProperties properties,
            IdGenerator ids) {
        this.client = clientProvider.getIfAvailable();
        this.presigner = presignerProvider.getIfAvailable();
        this.properties = properties;
        this.ids = ids;
    }

    @Override
    public void requireStoredImage(String objectKey) {
        requireConfigured();
        try {
            var object = client.headObject(HeadObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(objectKey)
                    .build());
            if (object.contentLength() <= 0
                    || object.contentLength() > properties.maxUploadBytes()
                    || !properties.allowedContentTypes().contains(object.contentType())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stored image is outside configured limits");
            }
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image has not been uploaded");
            }
            throw unavailable("Image storage unavailable", ex);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw unavailable("Image storage unavailable", ex);
        }
    }

    @Override
    public String createReadUrl(String objectKey) {
        requireStoredImage(objectKey);
        try {
            var presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(properties.presignDuration())
                    .getObjectRequest(
                            request -> request.bucket(properties.bucket()).key(objectKey))
                    .build();
            return presigner.presignGetObject(presignRequest).url().toString();
        } catch (Exception ex) {
            throw unavailable("Could not create image read URL", ex);
        }
    }

    @Override
    public UploadUrl createUploadUrl(UUID ownerId, String contentType, long contentLength) {
        if (!properties.allowedContentTypes().contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported image content type");
        }
        if (contentLength <= 0 || contentLength > properties.maxUploadBytes()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image size is outside the configured limit");
        }
        requireConfigured();
        try {
            ensureBucket();
            validateExpiry();
            String key = "social-content/" + ownerId + "/" + ids.nextId() + "/image";
            var putRequest = PutObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(key)
                    .contentType(contentType)
                    .contentLength(contentLength)
                    .build();
            var signedRequest = PutObjectPresignRequest.builder()
                    .signatureDuration(properties.presignDuration())
                    .putObjectRequest(putRequest)
                    .build();
            return new UploadUrl(
                    key,
                    presigner.presignPutObject(signedRequest).url().toString(),
                    contentType,
                    properties.presignDuration());
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw unavailable("Could not create image upload URL", ex);
        }
    }

    private void ensureBucket() {
        try {
            client.headBucket(
                    HeadBucketRequest.builder().bucket(properties.bucket()).build());
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404 && properties.createIfMissing()) {
                client.createBucket(CreateBucketRequest.builder()
                        .bucket(properties.bucket())
                        .build());
                return;
            }
            throw ex;
        }
    }

    private void validateExpiry() {
        Duration expiry = properties.presignDuration();
        if (expiry.isNegative() || expiry.isZero() || expiry.compareTo(Duration.ofDays(7)) > 0) {
            throw new IllegalStateException("Presigned URL expiry must be between 1 second and 7 days");
        }
    }

    private void requireConfigured() {
        if (!properties.enabled() || client == null || presigner == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not configured");
        }
    }

    private ResponseStatusException unavailable(String message, Exception cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message, cause);
    }
}
