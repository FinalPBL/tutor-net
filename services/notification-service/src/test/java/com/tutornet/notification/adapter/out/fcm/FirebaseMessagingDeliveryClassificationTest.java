package com.tutornet.notification.adapter.out.fcm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.DevicePresenceStore;
import com.tutornet.notification.application.port.out.PushDeliveryFailure;
import com.tutornet.notification.application.port.out.PushDeliveryResult;
import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.domain.Notification;
import com.tutornet.notification.platform.httpclient.RemoteServiceException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

class FirebaseMessagingDeliveryClassificationTest {
    @Test
    void activeConversationSuppressesOnlyTheMatchingUsersDevice() {
        UUID user = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        UUID viewingDevice = UUID.randomUUID();
        UUID otherDevice = UUID.randomUUID();
        var viewing = registration(viewingDevice, user, "viewing");
        var other = registration(otherDevice, user, "other");
        var presence = mock(DevicePresenceStore.class);
        var tokens = mock(PushTokenStore.class);
        when(presence.isViewing(user, viewingDevice, conversation, Instant.EPOCH))
                .thenReturn(true);
        when(tokens.removeIfCurrent(any())).thenReturn(false);
        var sent = new java.util.ArrayList<PushTokenStore.TokenRegistration>();

        PushDeliveryResult result = FirebaseMessagingDelivery.deliverTokens(
                List.of(viewing, other),
                registration -> FirebaseMessagingDelivery.shouldSuppress(
                        notification(user, conversation), registration, presence, Instant.EPOCH),
                sent::add,
                tokens);

        assertThat(result).isEqualTo(PushDeliveryResult.ACCEPTED);
        assertThat(sent).containsExactly(other);
        verify(presence).isViewing(user, viewingDevice, conversation, Instant.EPOCH);
        verify(presence).isViewing(user, otherDevice, conversation, Instant.EPOCH);
    }

    @Test
    void absentPresenceForTheNotificationConversationDoesNotSuppressPush() {
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID notificationConversation = UUID.randomUUID();
        var registration = registration(device, user, "token");
        var presence = mock(DevicePresenceStore.class);
        when(presence.isViewing(user, device, notificationConversation, Instant.EPOCH))
                .thenReturn(false);

        assertThat(FirebaseMessagingDelivery.shouldSuppress(
                        notification(user, notificationConversation), registration, presence, Instant.EPOCH))
                .isFalse();
        verify(presence).isViewing(user, device, notificationConversation, Instant.EPOCH);
    }

    @Test
    void suppressesOnlyWhenTheNotificationContainsAConversationId() {
        UUID user = UUID.randomUUID();
        var registration = registration(UUID.randomUUID(), user, "token");
        var presence = mock(DevicePresenceStore.class);
        Notification nonChat = new Notification(
                UUID.randomUUID(),
                user,
                Notification.Type.OFFER_ACCEPTED,
                "title",
                "body",
                Map.of(),
                "marketplace-service",
                "marketplace.offer.accepted",
                UUID.randomUUID(),
                null,
                Instant.EPOCH);

        assertThat(FirebaseMessagingDelivery.shouldSuppress(nonChat, registration, presence, Instant.EPOCH))
                .isFalse();
        verifyNoInteractions(presence);
    }

    @Test
    void redisFailureFailsOpenAndKeepsThePushEligible() {
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        var registration = registration(device, user, "token");
        var presence = mock(DevicePresenceStore.class);
        when(presence.isViewing(user, device, conversation, Instant.EPOCH))
                .thenThrow(new IllegalStateException("Redis unavailable"));

        assertThat(FirebaseMessagingDelivery.shouldSuppress(
                        notification(user, conversation), registration, presence, Instant.EPOCH))
                .isFalse();
    }

    @Test
    void reportsSuppressedWhenEveryRegisteredDeviceHasThatConversationOpen() {
        UUID user = UUID.randomUUID();
        UUID device = UUID.randomUUID();
        UUID conversation = UUID.randomUUID();
        var registration = registration(device, user, "token");
        var presence = mock(DevicePresenceStore.class);
        var tokens = mock(PushTokenStore.class);
        when(presence.isViewing(user, device, conversation, Instant.EPOCH)).thenReturn(true);

        PushDeliveryResult result = FirebaseMessagingDelivery.deliverTokens(
                List.of(registration),
                candidate -> FirebaseMessagingDelivery.shouldSuppress(
                        notification(user, conversation), candidate, presence, Instant.EPOCH),
                ignored -> {
                    throw new AssertionError("suppressed device must not receive an OS push");
                },
                tokens);

        assertThat(result).isEqualTo(PushDeliveryResult.SUPPRESSED);
        verifyNoInteractions(tokens);
    }

    @Test
    void throttlingTimeoutAndServerErrorsAreTransient() {
        assertThat(FirebaseMessagingDelivery.classify(HttpStatus.TOO_MANY_REQUESTS))
                .isInstanceOf(FcmTransientDeliveryFailure.class);
        assertThat(FirebaseMessagingDelivery.classify(HttpStatus.SERVICE_UNAVAILABLE))
                .isInstanceOf(FcmTransientDeliveryFailure.class);
        assertThat(FirebaseMessagingDelivery.classify(HttpStatus.REQUEST_TIMEOUT))
                .isInstanceOf(FcmTransientDeliveryFailure.class);
    }

    @Test
    void invalidRequestAndPermissionErrorsArePermanent() {
        assertThat(FirebaseMessagingDelivery.classify(HttpStatus.BAD_REQUEST))
                .isInstanceOf(FcmPermanentDeliveryFailure.class);
        assertThat(FirebaseMessagingDelivery.classify(HttpStatus.FORBIDDEN))
                .isInstanceOf(FcmPermanentDeliveryFailure.class);
    }

    @Test
    void classifiedProviderFailuresExposeRetryabilityToTheDeliveryDispatcher() {
        RuntimeException transientFailure = FirebaseMessagingDelivery.classify(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(transientFailure).isInstanceOf(PushDeliveryFailure.class);
        assertThat(((PushDeliveryFailure) transientFailure).retryable()).isTrue();

        RuntimeException permanentFailure = FirebaseMessagingDelivery.classify(HttpStatus.BAD_REQUEST);
        assertThat(permanentFailure).isInstanceOf(PushDeliveryFailure.class);
        assertThat(((PushDeliveryFailure) permanentFailure).retryable()).isFalse();
    }

    @Test
    void onlyExplicitUnregisteredDetailsAreTokenSpecific() {
        ProblemDetail response = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        response.setProperty(
                "error",
                java.util.Map.of(
                        "details",
                        List.of(java.util.Map.of(
                                "@type",
                                "type.googleapis.com/google.firebase.fcm.v1.FcmError",
                                "errorCode",
                                "UNREGISTERED"))));
        var stale = FirebaseMessagingDelivery.classify(new RemoteServiceException(HttpStatus.NOT_FOUND, response));
        assertThat(stale).isInstanceOf(FcmPermanentDeliveryFailure.class);
        assertThat(((FcmPermanentDeliveryFailure) stale).tokenSpecific()).isTrue();

        var other = FirebaseMessagingDelivery.classify(
                new RemoteServiceException(HttpStatus.NOT_FOUND, ProblemDetail.forStatus(HttpStatus.NOT_FOUND)));
        assertThat(other).isInstanceOf(FcmPermanentDeliveryFailure.class);
        assertThat(((FcmPermanentDeliveryFailure) other).tokenSpecific()).isFalse();
    }

    @Test
    void onlyFcmInvalidArgumentDetailsIdentifyAnInvalidRegistrationToken() {
        ProblemDetail invalidToken = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        invalidToken.setProperty(
                "error",
                java.util.Map.of(
                        "details",
                        List.of(java.util.Map.of(
                                "@type",
                                "type.googleapis.com/google.firebase.fcm.v1.FcmError",
                                "errorCode",
                                "INVALID_ARGUMENT"))));
        var stale =
                FirebaseMessagingDelivery.classify(new RemoteServiceException(HttpStatus.BAD_REQUEST, invalidToken));

        ProblemDetail invalidPayload = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        invalidPayload.setProperty(
                "error",
                java.util.Map.of(
                        "details",
                        List.of(java.util.Map.of(
                                "@type",
                                "type.googleapis.com/google.rpc.BadRequest",
                                "fieldViolations",
                                List.of(java.util.Map.of("field", "message.data", "description", "invalid"))))));
        var payloadFailure =
                FirebaseMessagingDelivery.classify(new RemoteServiceException(HttpStatus.BAD_REQUEST, invalidPayload));

        assertThat(stale).isInstanceOf(FcmPermanentDeliveryFailure.class);
        assertThat(((FcmPermanentDeliveryFailure) stale).tokenSpecific()).isTrue();
        assertThat(payloadFailure).isInstanceOf(FcmPermanentDeliveryFailure.class);
        assertThat(((FcmPermanentDeliveryFailure) payloadFailure).tokenSpecific())
                .isFalse();
    }

    @Test
    void removesConfirmedUnregisteredTokenAndContinuesToOtherDevices() {
        var store = mock(PushTokenStore.class);
        var stale = registration(UUID.randomUUID(), UUID.randomUUID(), "stale");
        var healthy = registration(UUID.randomUUID(), UUID.randomUUID(), "healthy");
        java.util.ArrayList<PushTokenStore.TokenRegistration> attempted = new java.util.ArrayList<>();
        FirebaseMessagingDelivery.deliverTokens(
                List.of(stale, healthy),
                device -> {
                    attempted.add(device);
                    if (device.equals(stale)) throw new FcmPermanentDeliveryFailure("unregistered", true);
                },
                store);
        assertThat(attempted).containsExactly(stale, healthy);
        verify(store).removeIfCurrent(stale);
        verify(store, never()).removeIfCurrent(healthy);
    }

    @Test
    void staleUnregisteredResponseCannotDeleteTokenReregisteredToAnotherOwner() {
        UUID deliveryOwner = UUID.randomUUID();
        UUID currentOwner = UUID.randomUUID();
        var stale = registration(UUID.randomUUID(), deliveryOwner, "shared-token");
        var current = registration(UUID.randomUUID(), currentOwner, "shared-token");
        Map<String, PushTokenStore.TokenRegistration> currentRegistrations = new HashMap<>();
        currentRegistrations.put("shared-token", current);

        var store = mock(PushTokenStore.class);
        when(store.removeIfCurrent(stale)).thenAnswer(invocation -> currentRegistrations.remove("shared-token", stale));

        assertThat(deliveryOwner).isNotEqualTo(currentOwner);
        FirebaseMessagingDelivery.deliverTokens(
                List.of(stale),
                device -> {
                    throw new FcmPermanentDeliveryFailure("unregistered", true);
                },
                store);

        assertThat(currentRegistrations).containsEntry("shared-token", current);
        verify(store).removeIfCurrent(stale);
    }

    @Test
    void stopsOnNonTokenSpecificPermanentFailure() {
        var store = mock(PushTokenStore.class);
        var first = registration(UUID.randomUUID(), UUID.randomUUID(), "first");
        var second = registration(UUID.randomUUID(), UUID.randomUUID(), "second");
        assertThatThrownBy(() -> FirebaseMessagingDelivery.deliverTokens(
                        List.of(first, second),
                        device -> {
                            throw new FcmPermanentDeliveryFailure("request rejected");
                        },
                        store))
                .isInstanceOf(FcmPermanentDeliveryFailure.class);
        verifyNoInteractions(store);
    }

    private static PushTokenStore.TokenRegistration registration(UUID id, UUID userId, String token) {
        return new PushTokenStore.TokenRegistration(id, userId, token);
    }

    private static Notification notification(UUID user, UUID conversation) {
        return new Notification(
                UUID.randomUUID(),
                user,
                Notification.Type.NEW_MESSAGE,
                "title",
                "body",
                Map.of("conversationId", conversation.toString()),
                "messaging-service",
                "messaging.message.sent",
                UUID.randomUUID(),
                null,
                Instant.EPOCH);
    }
}
