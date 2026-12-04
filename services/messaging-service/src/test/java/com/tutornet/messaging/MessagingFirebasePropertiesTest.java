package com.tutornet.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.messaging.infrastructure.MessagingFirebaseProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class MessagingFirebasePropertiesTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(Config.class)
            .withPropertyValues(
                    "messaging.firebase.enabled=true",
                    "messaging.firebase.project-id=approved-project",
                    "messaging.firebase.credentials-file=/etc/tutornet/firebase/service-account.json",
                    "messaging.firebase.firestore-emulator-host=127.0.0.1:8085",
                    "messaging.firebase.service-account-id=firebase-signer@approved-project.iam.gserviceaccount.com");

    @Test
    void bindsOptionalSignerIdWithoutRequiringCredentialMaterial() {
        context.run(application -> {
            MessagingFirebaseProperties properties = application.getBean(MessagingFirebaseProperties.class);
            assertThat(properties.enabled()).isTrue();
            assertThat(properties.credentialsFile()).isEqualTo("/etc/tutornet/firebase/service-account.json");
            assertThat(properties.firestoreEmulatorHost()).isEqualTo("127.0.0.1:8085");
            assertThat(properties.serviceAccountId())
                    .isEqualTo("firebase-signer@approved-project.iam.gserviceaccount.com");
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MessagingFirebaseProperties.class)
    static class Config {}
}
