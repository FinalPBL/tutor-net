package com.tutornet.notification.adapter.out.fcm;

import com.google.auth.oauth2.GoogleCredentials;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.domain.Notification;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Firebase HTTP v1 delivery using ADC/WIF; credentials are never read from source-controlled private keys. */
@Component
@ConditionalOnProperty(prefix = "firebase", name = "enabled", havingValue = "true")
public class FirebaseMessagingDelivery implements PushDeliveryPort {
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private final RestClient client;
    private final PushTokenStore tokens;
    private final GoogleCredentials credentials;
    private final String projectId;

    public FirebaseMessagingDelivery(RestClient.Builder builder, PushTokenStore tokens,
            FirebaseProperties properties) {
        this.client = builder.baseUrl("https://fcm.googleapis.com").build();
        this.tokens = tokens;
        this.projectId = properties.projectId();
        try {
            this.credentials = loadCredentials(properties).createScoped(List.of(SCOPE));
        } catch (IOException e) {
            throw new IllegalStateException("Firebase ADC/WIF credentials are unavailable", e);
        }
    }

    private static GoogleCredentials loadCredentials(FirebaseProperties properties) throws IOException {
        String credentialsFile = properties.credentialsFile();
        if (credentialsFile == null || credentialsFile.isBlank()) {
            return GoogleCredentials.getApplicationDefault();
        }
        try (InputStream input = new FileInputStream(credentialsFile)) {
            return GoogleCredentials.fromStream(input);
        }
    }

    @Override
    public void deliver(Notification notification) {
        try {
            credentials.refreshIfExpired();
            String accessToken = credentials.getAccessToken().getTokenValue();
            for (String token : tokens.tokensFor(notification.recipientUserId())) {
                client.post().uri("/v1/projects/{project}/messages:send", projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .headers(h -> h.setBearerAuth(accessToken))
                        .body(Map.of("message", Map.of("token", token,
                                "notification", Map.of("title", notification.title(), "body", notification.body()),
                                "data", notification.data())))
                        .retrieve().toBodilessEntity();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Firebase access token unavailable", e);
        }
    }
}
