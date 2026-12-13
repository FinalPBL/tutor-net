package com.tutornet.notification.feature;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.auth.oauth2.GoogleCredentials;
import com.tutornet.notification.adapter.out.fcm.FirebaseMessagingDelivery;
import com.tutornet.notification.adapter.out.fcm.FirebaseProperties;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class FirebaseDisabledTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of())
            .withUserConfiguration(Config.class);

    @Test
    void defaultFirebaseConfigurationStartsWithoutCredentials() {
        try (MockedStatic<GoogleCredentials> credentials = org.mockito.Mockito.mockStatic(GoogleCredentials.class)) {
            context.run(c -> {
                assertThat(c.getStartupFailure()).isNull();
                assertThat(c).doesNotHaveBean(FirebaseMessagingDelivery.class);
            });

            credentials.verifyNoInteractions();
        }
    }

    @Test
    void explicitlyDisabledFirebaseDoesNotConstructADCClient() {
        try (MockedStatic<GoogleCredentials> credentials = org.mockito.Mockito.mockStatic(GoogleCredentials.class)) {
            context.withPropertyValues("firebase.enabled=false").run(c -> {
                assertThat(c.getStartupFailure()).isNull();
                assertThat(c).doesNotHaveBean(FirebaseMessagingDelivery.class);
            });

            credentials.verifyNoInteractions();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(FirebaseProperties.class)
    @Import(FirebaseMessagingDelivery.class)
    static class Config {}
}
