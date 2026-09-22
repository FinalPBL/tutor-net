package com.tutornet.profile.adapter.out.storage;

import com.tutornet.profile.application.error.ApiException;
import io.minio.*;
import io.minio.http.Method;
import java.io.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ObjectStorage {
    private final MinioClient client, publicClient;
    private final String bucket;
    private final int expiry;

    private final java.time.Clock clock;

    public ObjectStorage(
            @Value("${profile.storage.endpoint}") String endpoint,
            @Value("${profile.storage.public-endpoint:${profile.storage.endpoint}}") String publicEndpoint,
            @Value("${profile.storage.access-key}") String key,
            @Value("${profile.storage.secret-key}") String secret,
            @Value("${profile.storage.bucket:profile-v2}") String bucket,
            @Value("${profile.storage.url-seconds:300}") int expiry,
            java.time.Clock clock) {
        this.clock = clock;
        this.client = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(key, secret)
                .build();
        this.publicClient = MinioClient.builder()
                .endpoint(publicEndpoint)
                .region("us-east-1")
                .credentials(key, secret)
                .build();
        this.bucket = bucket;
        this.expiry = expiry;
        if (expiry < 1 || expiry > 604800) throw new IllegalArgumentException("Invalid URL expiry");
    }

    private void ensure() throws Exception {
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
            try {
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            } catch (Exception e) {
                if (!client.bucketExists(
                        BucketExistsArgs.builder().bucket(bucket).build())) throw e;
            }
    }

    public void put(String key, byte[] bytes, String type) {
        try {
            ensure();
            client.putObject(PutObjectArgs.builder().bucket(bucket).object(key).stream(
                            new ByteArrayInputStream(bytes), bytes.length, -1)
                    .contentType(type)
                    .build());
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public void remove(String key) {
        if (key == null) return;
        try {
            client.removeObject(
                    RemoveObjectArgs.builder().bucket(bucket).object(key).build());
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public Map<String, Object> url(String key) {
        try {
            client.statObject(
                    StatObjectArgs.builder().bucket(bucket).object(key).build());
            String url = publicClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(key)
                    .expiry(expiry, TimeUnit.SECONDS)
                    .build());
            return Map.of(
                    "url",
                    url,
                    "expiresAt",
                    Instant.now(clock).plusSeconds(expiry).toString());
        } catch (Exception e) {
            throw unavailable();
        }
    }

    public List<String> olderThan(Instant cutoff) {
        try {
            ensure();
            List<String> keys = new ArrayList<>();
            for (var item : client.listObjects(ListObjectsArgs.builder()
                    .bucket(bucket)
                    .prefix("profiles/")
                    .recursive(true)
                    .build())) {
                var v = item.get();
                if (!v.isDir() && v.lastModified().toInstant().isBefore(cutoff)) keys.add(v.objectName());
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
