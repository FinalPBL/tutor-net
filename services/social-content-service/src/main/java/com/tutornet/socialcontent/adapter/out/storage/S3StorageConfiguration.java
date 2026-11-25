package com.tutornet.socialcontent.adapter.out.storage;

import java.net.URI;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(S3StorageProperties.class)
public class S3StorageConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "social-content.storage", name = "enabled", havingValue = "true")
    S3Client s3Client(S3StorageProperties properties) {
        requireBucket(properties);
        var builder = S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentialsProvider(properties))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(properties.pathStyleAccess() || hasText(properties.endpoint()))
                        .build());
        if (hasText(properties.endpoint())) builder.endpointOverride(URI.create(properties.endpoint()));
        return builder.build();
    }

    @Bean
    @Qualifier("socialContentS3Presigner")
    @ConditionalOnProperty(prefix = "social-content.storage", name = "enabled", havingValue = "true")
    S3Presigner s3Presigner(S3StorageProperties properties) {
        requireBucket(properties);
        String signingEndpoint =
                hasText(properties.publicEndpoint()) ? properties.publicEndpoint() : properties.endpoint();
        var builder = S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(credentialsProvider(properties))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(properties.pathStyleAccess() || hasText(signingEndpoint))
                        .build());
        if (hasText(signingEndpoint)) builder.endpointOverride(URI.create(signingEndpoint));
        return builder.build();
    }

    private static AwsCredentialsProvider credentialsProvider(S3StorageProperties properties) {
        if (hasText(properties.accessKey()) && hasText(properties.secretKey())) {
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        }
        return DefaultCredentialsProvider.create();
    }

    private static void requireBucket(S3StorageProperties properties) {
        if (!hasText(properties.bucket())) throw new IllegalStateException("S3 bucket is required when enabled");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
