package com.tutornet.profile.adapter.out.storage;

import com.tutornet.profile.application.error.ApiException;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Component
public class ObjectStorage {
    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private final int expiry;
    private final boolean createIfMissing;
    private final Clock clock;

    @Autowired
    public ObjectStorage(
            @Value("${profile.storage.endpoint:}") String endpoint,
            @Value("${profile.storage.public-endpoint:}") String publicEndpoint,
            @Value("${profile.storage.access-key:}") String accessKey,
            @Value("${profile.storage.secret-key:}") String secretKey,
            @Value("${profile.storage.bucket:profile-v2}") String bucket,
            @Value("${profile.storage.region:us-east-1}") String region,
            @Value("${profile.storage.path-style-access:false}") boolean pathStyleAccess,
            @Value("${profile.storage.create-if-missing:true}") boolean createIfMissing,
            @Value("${profile.storage.url-seconds:300}") int expiry,
            Clock clock) {
        this(
                buildClient(endpoint, region, accessKey, secretKey, pathStyleAccess),
                buildPresigner(endpoint, publicEndpoint, region, accessKey, secretKey, pathStyleAccess),
                bucket,
                expiry,
                createIfMissing,
                clock);
    }

    ObjectStorage(
            S3Client client, S3Presigner presigner, String bucket, int expiry, boolean createIfMissing, Clock clock) {
        if (bucket == null || bucket.isBlank()) throw new IllegalArgumentException("Storage bucket is required");
        if (expiry < 1 || expiry > 604800) throw new IllegalArgumentException("Invalid URL expiry");
        this.client = client;
        this.presigner = presigner;
        this.bucket = bucket;
        this.expiry = expiry;
        this.createIfMissing = createIfMissing;
        this.clock = clock;
    }

    static AwsCredentialsProvider credentialsProvider(String endpoint, String accessKey, String secretKey) {
        if (endpoint != null
                && !endpoint.isBlank()
                && accessKey != null
                && !accessKey.isBlank()
                && secretKey != null
                && !secretKey.isBlank()) {
            return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
        }
        return DefaultCredentialsProvider.create();
    }

    private static S3Client buildClient(
            String endpoint, String region, String accessKey, String secretKey, boolean pathStyleAccess) {
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider(endpoint, accessKey, secretKey))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyleAccess || hasEndpoint(endpoint))
                        .build());
        if (hasEndpoint(endpoint)) builder.endpointOverride(URI.create(endpoint));
        return builder.build();
    }

    private static S3Presigner buildPresigner(
            String endpoint,
            String publicEndpoint,
            String region,
            String accessKey,
            String secretKey,
            boolean pathStyleAccess) {
        var signingEndpoint = hasEndpoint(publicEndpoint) ? publicEndpoint : endpoint;
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(
                        credentialsProvider(hasEndpoint(endpoint) ? endpoint : publicEndpoint, accessKey, secretKey))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(pathStyleAccess || hasEndpoint(signingEndpoint))
                        .build());
        if (hasEndpoint(signingEndpoint)) builder.endpointOverride(URI.create(signingEndpoint));
        return builder.build();
    }

    private static boolean hasEndpoint(String endpoint) {
        return endpoint != null && !endpoint.isBlank();
    }

    private void ensure() {
        if (!createIfMissing) return;
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(bucket).build());
        } catch (S3Exception e) {
            if (e.statusCode() != 404) throw e;
            client.createBucket(CreateBucketRequest.builder().bucket(bucket).build());
        }
    }

    public void put(String key, byte[] bytes, String type) {
        try {
            ensure();
            client.putObject(
                    software.amazon.awssdk.services.s3.model.PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType(type)
                            .contentLength((long) bytes.length)
                            .build(),
                    RequestBody.fromInputStream(new ByteArrayInputStream(bytes), bytes.length));
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public void remove(String key) {
        if (key == null) return;
        try {
            client.deleteObject(
                    DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public java.util.Map<String, Object> url(String key) {
        try {
            client.headObject(
                    HeadObjectRequest.builder().bucket(bucket).key(key).build());
            var request = GetObjectRequest.builder().bucket(bucket).key(key).build();
            var presigned = presigner.presignGetObject(GetObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofSeconds(expiry))
                    .getObjectRequest(request)
                    .build());
            return java.util.Map.of(
                    "url", presigned.url().toString(),
                    "expiresAt", Instant.now(clock).plusSeconds(expiry).toString());
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public List<String> olderThan(Instant cutoff) {
        try {
            ensure();
            var keys = new ArrayList<String>();
            var pages = client.listObjectsV2Paginator(ListObjectsV2Request.builder()
                    .bucket(bucket)
                    .prefix("profiles/")
                    .build());
            for (var page : pages) {
                for (var object : page.contents()) {
                    if (object.lastModified() != null && object.lastModified().isBefore(cutoff)) {
                        keys.add(object.key());
                    }
                }
            }
            return keys;
        } catch (Exception e) {
            throw unavailable();
        }
    }

    private ApiException unavailable() {
        return new ApiException(503, "STORAGE_UNAVAILABLE", "Object storage is unavailable");
    }
}
