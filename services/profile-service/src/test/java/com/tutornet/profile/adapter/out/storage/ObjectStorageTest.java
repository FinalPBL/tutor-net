package com.tutornet.profile.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class ObjectStorageTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC);

    @Test
    void usesS3PutAndDoesNotCreateBucketsWhenCreationIsDisabled() {
        var putRequest = new AtomicReference<PutObjectRequest>();
        var calls = new ArrayList<String>();
        var client = s3Client((proxy, method, args) -> {
            calls.add(method.getName());
            if (method.getName().equals("putObject")) {
                putRequest.set((PutObjectRequest) args[0]);
            }
            return null;
        });
        var storage = new ObjectStorage(client, presigner(), "profile", 300, false, CLOCK);

        storage.put("profiles/avatar.png", new byte[] {1, 2, 3}, "image/png");

        assertThat(putRequest.get()).isNotNull();
        assertThat(putRequest.get().bucket()).isEqualTo("profile");
        assertThat(putRequest.get().key()).isEqualTo("profiles/avatar.png");
        assertThat(putRequest.get().contentType()).isEqualTo("image/png");
        assertThat(calls).containsExactly("putObject");
    }

    @Test
    void signsUrlsWithTheConfiguredBucketAndExpiry() {
        var headRequest = new AtomicReference<HeadObjectRequest>();
        var client = s3Client((proxy, method, args) -> {
            if (method.getName().equals("headObject")) {
                headRequest.set((HeadObjectRequest) args[0]);
                return HeadObjectResponse.builder().build();
            }
            return null;
        });
        var storage = new ObjectStorage(client, presigner(), "profile", 300, false, CLOCK);

        var result = storage.url("profiles/avatar.png");

        assertThat(result.get("url").toString()).contains("https://profile.s3.example.test/profiles/avatar.png");
        assertThat(result).containsEntry("expiresAt", "2026-01-02T03:09:05Z");
        assertThat(headRequest.get().bucket()).isEqualTo("profile");
        assertThat(headRequest.get().key()).isEqualTo("profiles/avatar.png");
    }

    @Test
    void usesStaticCredentialsOnlyForExplicitLocalEndpointCredentials() {
        AwsCredentialsProvider local = ObjectStorage.credentialsProvider("http://minio:9000", "local", "secret");
        AwsCredentialsProvider aws = ObjectStorage.credentialsProvider("", "", "");

        assertThat(local).isInstanceOf(StaticCredentialsProvider.class);
        assertThat(aws).isInstanceOf(DefaultCredentialsProvider.class);
    }

    private static S3Client s3Client(InvocationHandler handler) {
        return (S3Client)
                Proxy.newProxyInstance(S3Client.class.getClassLoader(), new Class<?>[] {S3Client.class}, handler);
    }

    private static S3Presigner presigner() {
        return S3Presigner.builder()
                .region(Region.US_EAST_1)
                .credentialsProvider(
                        StaticCredentialsProvider.create(AwsBasicCredentials.create("test-access", "test-secret")))
                .endpointOverride(URI.create("https://s3.example.test"))
                .build();
    }
}
