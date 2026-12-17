package com.tutornet.notification.adapter.out.fcm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import com.tutornet.notification.application.port.out.DevicePresenceStore;
import com.tutornet.notification.application.port.out.PushDeliveryPort;
import com.tutornet.notification.application.port.out.PushDeliveryResult;
import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.platform.httpclient.RemoteServiceException;
import com.tutornet.notification.platform.web.error.ConfigurationException;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final Optional<DevicePresenceStore> presence;
    private final Clock clock;
    private final GoogleCredentials credentials;
    private final String projectId;

    @Autowired
    public FirebaseMessagingDelivery(
            RestClient.Builder builder,
            PushTokenStore tokens,
            Optional<DevicePresenceStore> presence,
            Clock clock,
            FirebaseProperties properties,
            ObjectMapper objectMapper) {
        this.projectId = requireProjectId(properties.projectId());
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
        this.presence = presence;
        this.clock = clock;
        try {
            this.credentials = loadCredentials(properties).createScoped(List.of(SCOPE));
        } catch (IOException e) {
            throw new ConfigurationException(
                    "Firebase credentials are unavailable; configure FIREBASE_CREDENTIALS_FILE or Application Default Credentials (ADC/WIF)",
                    e);
        }
    }

    private static String requireProjectId(String projectId) {
        if (projectId == null || projectId.isBlank()) {
            throw new ConfigurationException("FIREBASE_PROJECT_ID is required when firebase.enabled=true");
        }
        return projectId.strip();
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
        Instant now = clock.instant();
        Set<UUID> suppressed = new HashSet<>();
        presence.ifPresent(store -> registrations.stream()
                .filter(registration -> shouldSuppress(notification, registration, store, now))
                .forEach(registration -> suppressed.add(registration.id())));
        if (suppressed.size() == registrations.size()) return PushDeliveryResult.SUPPRESSED;
        String accessToken = accessToken();
        return deliverTokens(
                registrations,
                registration -> suppressed.contains(registration.id()),
                registration -> send(notification, registration.token(), accessToken),
                tokens);
    }

    static boolean deliverTokens(
            List<PushTokenStore.TokenRegistration> registrations,
            Consumer<PushTokenStore.TokenRegistration> send,
            PushTokenStore tokens) {
        return deliverTokens(registrations, ignored -> false, send, tokens) == PushDeliveryResult.ACCEPTED;
    }

    static PushDeliveryResult deliverTokens(
            List<PushTokenStore.TokenRegistration> registrations,
            Predicate<PushTokenStore.TokenRegistration> suppress,
            Consumer<PushTokenStore.TokenRegistration> send,
            PushTokenStore tokens) {
        boolean accepted = false;
        boolean suppressed = false;
        for (PushTokenStore.TokenRegistration registration : registrations) {
            if (suppress.test(registration)) {
                suppressed = true;
                continue;
            }
            try {
                send.accept(registration);
                accepted = true;
            } catch (FcmPermanentDeliveryFailure failure) {
                if (!failure.tokenSpecific()) throw failure;
                tokens.removeIfCurrent(registration);
            }
        }
        if (accepted) return PushDeliveryResult.ACCEPTED;
        return suppressed ? PushDeliveryResult.SUPPRESSED : PushDeliveryResult.NO_ACTIVE_DEVICES;
    }

    static boolean shouldSuppress(
            Notification notification,
            PushTokenStore.TokenRegistration registration,
            DevicePresenceStore presence,
            Instant now) {
        if (notification.type() != Notification.Type.NEW_MESSAGE) return false;
        UUID conversationId;
        try {
            conversationId = UUID.fromString(notification.data().get("conversationId"));
        } catch (RuntimeException missingOrInvalid) {
            return false;
        }
        try {
            return presence.isViewing(registration.userId(), registration.id(), conversationId, now);
        } catch (RuntimeException unavailable) {
            // Missing/stale infrastructure must not discard a push; presence is only a best-effort hint.
            return false;
        }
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
        int status = failure.status().value();
        if ((status == 404 && hasFcmError(failure.problem(), "UNREGISTERED"))
                || (status == 400 && hasFcmError(failure.problem(), "INVALID_ARGUMENT"))) {
            return new FcmPermanentDeliveryFailure("Firebase rejected an invalid device token", true);
        }
        return classify(failure.status());
    }

    private static boolean hasFcmError(org.springframework.http.ProblemDetail problem, String errorCode) {
        if (problem == null || problem.getProperties() == null) return false;
        Object error = problem.getProperties().get("error");
        if (!(error instanceof Map<?, ?> errorMap)) return false;
        Object details = errorMap.get("details");
        if (!(details instanceof Collection<?> entries)) return false;
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> detail)) continue;
            if ("type.googleapis.com/google.firebase.fcm.v1.FcmError".equals(detail.get("@type"))
                    && errorCode.equals(detail.get("errorCode"))) return true;
        }
        return false;
    }
}
