package com.tutornet.messaging.infrastructure;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.FirestoreOptions;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The Firebase project that holds chat messages (ADR 0002). Credentials come from a service-account file, or
 * Application Default Credentials (GOOGLE_APPLICATION_CREDENTIALS) when no file is set.
 */
@Configuration
@ConditionalOnProperty(prefix = "messaging.firebase", name = "enabled", havingValue = "true")
public class FirebaseConfiguration {

    @Bean(destroyMethod = "delete")
    FirebaseApp firebaseApp(
            @Value("${messaging.firebase.project-id}") String projectId,
            @Value("${messaging.firebase.credentials-file:}") String credentialsFile,
            @Value("${messaging.firebase.firestore-emulator-host:}") String emulatorHost)
            throws IOException {
        if (projectId.isBlank()) throw new IllegalStateException("messaging.firebase.project-id is required");
        FirebaseOptions.Builder options = FirebaseOptions.builder()
                .setCredentials(credentials(credentialsFile))
                .setProjectId(projectId);
        if (!emulatorHost.isBlank()) {
            options.setFirestoreOptions(FirestoreOptions.newBuilder()
                    .setProjectId(projectId)
                    .setEmulatorHost(emulatorHost)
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
