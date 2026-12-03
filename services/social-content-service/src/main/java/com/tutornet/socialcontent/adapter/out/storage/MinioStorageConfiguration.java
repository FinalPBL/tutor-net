package com.tutornet.socialcontent.adapter.out.storage;

import io.minio.MinioClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MinioStorageProperties.class)
public class MinioStorageConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "social-content.storage", name = "enabled", havingValue = "true")
    MinioClient minioClient(MinioStorageProperties properties) {
        if (isBlank(properties.endpoint())
                || isBlank(properties.accessKey())
                || isBlank(properties.secretKey())
                || isBlank(properties.bucket())) {
            throw new IllegalStateException(
                    "MinIO endpoint, bucket, access key, and secret key are required when enabled");
        }
        return MinioClient.builder()
                .endpoint(properties.endpoint())
                .credentials(properties.accessKey(), properties.secretKey())
                .build();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
