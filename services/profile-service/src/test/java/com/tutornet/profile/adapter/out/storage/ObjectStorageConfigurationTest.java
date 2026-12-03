package com.tutornet.profile.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ObjectStorageConfigurationTest {

    @Test
    void constructorInjectionCreatesObjectStorageBean() {
        new ApplicationContextRunner()
                .withUserConfiguration(ObjectStorage.class)
                .withBean(Clock.class, () -> Clock.fixed(Instant.EPOCH, ZoneOffset.UTC))
                .withPropertyValues(
                        "profile.storage.endpoint=",
                        "profile.storage.public-endpoint=",
                        "profile.storage.access-key=",
                        "profile.storage.secret-key=",
                        "profile.storage.bucket=profile",
                        "profile.storage.region=us-east-1",
                        "profile.storage.create-if-missing=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ObjectStorage.class);
                });
    }
}
