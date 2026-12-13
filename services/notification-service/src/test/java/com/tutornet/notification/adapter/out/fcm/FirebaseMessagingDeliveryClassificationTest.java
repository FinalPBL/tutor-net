package com.tutornet.notification.adapter.out.fcm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.PushDeliveryFailure;
import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.platform.httpclient.RemoteServiceException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

class FirebaseMessagingDeliveryClassificationTest {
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
}
