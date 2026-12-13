package com.tutornet.notification.adapter.out.fcm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.application.port.out.PushDeliveryResult;
import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.platform.httpclient.RemoteServiceException;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Firebase HTTP v1 delivery using ADC/WIF; credentials are never read from source-controlled private keys. */
@Component
@ConditionalOnProperty(prefix = "firebase", name = "enabled", havingValue = "true")
public class FirebaseMessagingDelivery implements PushDeliveryPort {
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private final RestClient client;
    private final PushTokenStore tokens;
    private final GoogleCredentials credentials;
    private final String projectId;

    public FirebaseMessagingDelivery(
            RestClient.Builder builder,
            PushTokenStore tokens,
            FirebaseProperties properties,
            ObjectMapper objectMapper) {
        this.client = builder.baseUrl("https://fcm.googleapis.com")
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    ProblemDetail problem = null;
                    try {
                        problem = objectMapper.readValue(response.getBody(), ProblemDetail.class);
                    } catch (Exception ignored) {
                        // Keep the status classification when FCM returns a non-ProblemDetail body.
                    }
                    throw new RemoteServiceException(response.getStatusCode(), problem);
                })
                .build();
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
        if (credentialsFile == null || credentialsFile.isBlank()) return GoogleCredentials.getApplicationDefault();
        try (InputStream input = new FileInputStream(credentialsFile)) {
            return GoogleCredentials.fromStream(input);
        }
    }

    @Override
    public PushDeliveryResult deliver(Notification notification) {
        List<PushTokenStore.TokenRegistration> registrations = tokens.registrationsFor(notification.recipientUserId());
        if (registrations.isEmpty()) return PushDeliveryResult.NO_ACTIVE_DEVICES;
        String accessToken = accessToken();
        boolean accepted = deliverTokens(
                registrations, registration -> send(notification, registration.token(), accessToken), tokens);
        return accepted ? PushDeliveryResult.ACCEPTED : PushDeliveryResult.NO_ACTIVE_DEVICES;
    }

    static boolean deliverTokens(
            List<PushTokenStore.TokenRegistration> registrations,
            Consumer<PushTokenStore.TokenRegistration> send,
            PushTokenStore tokens) {
        boolean accepted = false;
        for (PushTokenStore.TokenRegistration registration : registrations) {
            try {
                send.accept(registration);
                accepted = true;
            } catch (FcmPermanentDeliveryFailure failure) {
                if (!failure.tokenSpecific()) throw failure;
                tokens.removeIfCurrent(registration);
            }
        }
        return accepted;
    }

    private String accessToken() {
        try {
            credentials.refreshIfExpired();
            var token = credentials.getAccessToken();
            if (token == null || token.getTokenValue() == null) {
                throw new FcmTransientDeliveryFailure("Firebase access token unavailable");
            }
            return token.getTokenValue();
        } catch (IOException e) {
            throw new FcmTransientDeliveryFailure("Firebase access token unavailable", e);
        }
    }

    private void send(Notification notification, String token, String accessToken) {
        try {
            client.post()
                    .uri("/v1/projects/{project}/messages:send", projectId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> h.setBearerAuth(accessToken))
                    .body(Map.of(
                            "message",
                            Map.of(
                                    "token",
                                    token,
                                    "notification",
                                    Map.of("title", notification.title(), "body", notification.body()),
                                    "data",
                                    notification.data())))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RemoteServiceException e) {
            throw classify(e);
        } catch (RestClientException e) {
            throw new FcmTransientDeliveryFailure("Firebase push provider is unavailable", e);
        }
    }

    static RuntimeException classify(HttpStatusCode status) {
        int code = status.value();
        if (code == 408 || code == 429 || code >= 500) {
            return new FcmTransientDeliveryFailure("Firebase push provider returned HTTP " + code);
        }
        if (status.is4xxClientError()) {
            return new FcmPermanentDeliveryFailure("Firebase rejected this push request with HTTP " + code);
        }
        return new FcmTransientDeliveryFailure("Firebase push provider returned HTTP " + code);
    }

    static RuntimeException classify(RemoteServiceException failure) {
        if (failure.status().value() == 404 && isUnregisteredToken(failure.problem())) {
            return new FcmPermanentDeliveryFailure("Firebase rejected an unregistered device token", true);
        }
        return classify(failure.status());
    }

    private static boolean isUnregisteredToken(org.springframework.http.ProblemDetail problem) {
        if (problem == null || problem.getProperties() == null) return false;
        Object error = problem.getProperties().get("error");
        if (!(error instanceof Map<?, ?> errorMap)) return false;
        Object details = errorMap.get("details");
        if (!(details instanceof Collection<?> entries)) return false;
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> detail)) continue;
            if ("type.googleapis.com/google.firebase.fcm.v1.FcmError".equals(detail.get("@type"))
                    && "UNREGISTERED".equals(detail.get("errorCode"))) return true;
        }
        return false;
    }
}
