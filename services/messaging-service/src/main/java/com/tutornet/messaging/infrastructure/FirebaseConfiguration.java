package com.tutornet.messaging.infrastructure;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Firebase project that holds chat messages (ADR 0002). Credentials come from a service-account file, or
 * Application Default Credentials (GOOGLE_APPLICATION_CREDENTIALS) when no file is set.
 */
@Configuration
@EnableConfigurationProperties(MessagingFirebaseProperties.class)
@ConditionalOnProperty(prefix = "messaging.firebase", name = "enabled", havingValue = "true")
public class FirebaseConfiguration {

    @Bean(destroyMethod = "delete")
    FirebaseApp firebaseApp(
            MessagingFirebaseProperties properties)
            throws IOException {
        String projectId = properties.projectId();
        if (projectId.isBlank()) throw new IllegalStateException("messaging.firebase.project-id is required");
        FirebaseOptions.Builder options = FirebaseOptions.builder()
                .setCredentials(credentials(properties.credentialsFile()))
                .setProjectId(projectId);
        if (!properties.serviceAccountId().isBlank()) {
            options.setServiceAccountId(properties.serviceAccountId());
        }
        if (!properties.firestoreEmulatorHost().isBlank()) {
            options.setFirestoreOptions(FirestoreOptions.newBuilder()
                    .setProjectId(projectId)
                    .setEmulatorHost(properties.firestoreEmulatorHost())
                    .build());
        }
        return FirebaseApp.initializeApp(options.build(), "messaging-service");
    }

    private static GoogleCredentials credentials(String file) throws IOException {
        if (file.isBlank()) return GoogleCredentials.getApplicationDefault();
        try (InputStream in = new FileInputStream(file)) {
            return GoogleCredentials.fromStream(in);
        }
    }
}
