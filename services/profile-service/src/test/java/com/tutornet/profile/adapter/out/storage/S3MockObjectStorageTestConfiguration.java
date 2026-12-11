package com.tutornet.profile.adapter.out.storage;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@TestConfiguration(proxyBeanMethods = false)
public class S3MockObjectStorageTestConfiguration {

    @Bean
    @Primary
    ObjectStorage s3MockObjectStorage(@Value("${test.s3.endpoint}") String endpoint) {
        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create("accessKey", "secretKey"));
        var s3Configuration =
                S3Configuration.builder().pathStyleAccessEnabled(true).build();
        var client = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1)
                .credentialsProvider(credentials)
                .serviceConfiguration(s3Configuration)
                .build();
        var presigner = S3Presigner.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1)
                .credentialsProvider(credentials)
                .serviceConfiguration(s3Configuration)
                .build();
        return new ObjectStorage(client, presigner, "profile-v2", 300, java.time.Clock.systemUTC());
    }
}
