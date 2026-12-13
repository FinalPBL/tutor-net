package com.tutornet.notification.feature;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.tutornet.notification.adapter.out.fcm.FirebaseMessagingDelivery;
import com.tutornet.notification.adapter.out.fcm.FirebaseProperties;
import com.tutornet.notification.application.port.out.PushTokenStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.web.client.RestClient;

class FirebaseCredentialsSourceTest {
    @TempDir
    Path tempDir;

    @Test
    void configuredCredentialsFileIsUsedInsteadOfImplicitAdc() throws IOException {
        Path credentialsFile = tempDir.resolve("firebase-service-account.json");
        Files.writeString(credentialsFile, "{}\n");
        GoogleCredentials fileCredentials = mock(GoogleCredentials.class);
        when(fileCredentials.createScoped(any(List.class))).thenReturn(fileCredentials);

        try (MockedStatic<GoogleCredentials> googleCredentials =
                org.mockito.Mockito.mockStatic(GoogleCredentials.class)) {
            googleCredentials
                    .when(() -> GoogleCredentials.fromStream(any(InputStream.class)))
                    .thenReturn(fileCredentials);
            new FirebaseMessagingDelivery(
                    RestClient.builder(),
                    mock(PushTokenStore.class),
                    Optional.empty(),
                    Clock.systemUTC(),
                    new FirebaseProperties(true, "approved-project", credentialsFile.toString()),
                    new ObjectMapper());

            googleCredentials.verify(() -> GoogleCredentials.fromStream(any(InputStream.class)));
            googleCredentials.verifyNoMoreInteractions();
        }
    }

    @Test
    void blankCredentialsFilePreservesApplicationDefaultCredentials() throws IOException {
        GoogleCredentials adcCredentials = mock(GoogleCredentials.class);
        when(adcCredentials.createScoped(any(List.class))).thenReturn(adcCredentials);

        try (MockedStatic<GoogleCredentials> googleCredentials =
                org.mockito.Mockito.mockStatic(GoogleCredentials.class)) {
            googleCredentials.when(GoogleCredentials::getApplicationDefault).thenReturn(adcCredentials);
            new FirebaseMessagingDelivery(
                    RestClient.builder(),
                    mock(PushTokenStore.class),
                    Optional.empty(),
                    Clock.systemUTC(),
                    new FirebaseProperties(true, "approved-project", ""),
                    new ObjectMapper());

            googleCredentials.verify(GoogleCredentials::getApplicationDefault);
            googleCredentials.verifyNoMoreInteractions();
        }
    }
}
