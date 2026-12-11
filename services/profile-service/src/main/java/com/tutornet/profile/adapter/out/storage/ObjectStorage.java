package com.tutornet.profile.adapter.out.storage;

import com.tutornet.profile.application.error.ApiException;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Component
public class ObjectStorage {
    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private final int expiry;
    private final Clock clock;

    @Autowired
    public ObjectStorage(
            @Value("${profile.storage.bucket:}") String bucket,
            @Value("${profile.storage.region:us-east-1}") String region,
            @Value("${profile.storage.url-seconds:300}") int expiry,
            Clock clock) {
        this(
                buildClient(region),
                buildPresigner(region),
                bucket,
                expiry,
                clock);
    }

    ObjectStorage(
            S3Client client, S3Presigner presigner, String bucket, int expiry, Clock clock) {
        if (bucket == null || bucket.isBlank()) throw new IllegalArgumentException("Storage bucket is required");
        if (expiry < 1 || expiry > 604800) throw new IllegalArgumentException("Invalid URL expiry");
        this.client = client;
        this.presigner = presigner;
        this.bucket = bucket;
        this.expiry = expiry;
        this.clock = clock;
    }

    static AwsCredentialsProvider credentialsProvider() {
        return DefaultCredentialsProvider.create();
    }

    private static S3Client buildClient(String region) {
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider());
        return builder.build();
    }

    private static S3Presigner buildPresigner(String region) {
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider());
        return builder.build();
    }

    public void put(String key, byte[] bytes, String type) {
        try {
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
