package com.tutornet.notification.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.notification.adapter.out.fcm.FirebaseMessagingDelivery;
import com.tutornet.notification.adapter.out.fcm.FirebaseProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class FirebaseDisabledTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of())
            .withUserConfiguration(Config.class)
            .withPropertyValues("firebase.enabled=false");

    @Test
    void disabledFirebaseDoesNotConstructADCClient() {
        context.run(c -> assertThat(c).doesNotHaveBean(FirebaseMessagingDelivery.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FirebaseProperties.class)
    static class Config {}
}
