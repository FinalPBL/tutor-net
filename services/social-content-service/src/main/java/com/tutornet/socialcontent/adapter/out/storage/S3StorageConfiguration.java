package com.tutornet.socialcontent.adapter.out.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(S3StorageProperties.class)
public class S3StorageConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "social-content.storage", name = "enabled", havingValue = "true")
    S3Client s3Client(S3StorageProperties properties) {
        requireBucket(properties);
        requireRegion(properties);
        return S3Client.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "social-content.storage", name = "enabled", havingValue = "true")
    S3Presigner s3Presigner(S3StorageProperties properties) {
        requireBucket(properties);
        requireRegion(properties);
        return S3Presigner.builder()
                .region(Region.of(properties.region()))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    private static void requireBucket(S3StorageProperties properties) {
        if (!hasText(properties.bucket())) throw new IllegalStateException("S3 bucket is required when enabled");
    }

    private static void requireRegion(S3StorageProperties properties) {
        if (!hasText(properties.region())) throw new IllegalStateException("S3 region is required when enabled");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
