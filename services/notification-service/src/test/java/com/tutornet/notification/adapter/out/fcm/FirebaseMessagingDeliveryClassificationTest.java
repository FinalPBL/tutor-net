package com.tutornet.notification.adapter.out.fcm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.tutornet.notification.application.port.out.PushTokenStore;
import com.tutornet.notification.platform.httpclient.RemoteServiceException;
import java.util.List;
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
    void onlyExplicitUnregisteredDetailsAreTokenSpecific() {
        ProblemDetail response = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        response.setProperty("error", java.util.Map.of("details", List.of(java.util.Map.of(
                "@type", "type.googleapis.com/google.firebase.fcm.v1.FcmError", "errorCode", "UNREGISTERED"))));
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
        java.util.ArrayList<String> attempted = new java.util.ArrayList<>();
        FirebaseMessagingDelivery.deliverTokens(List.of("stale", "healthy"), token -> {
            attempted.add(token);
            if (token.equals("stale")) throw new FcmPermanentDeliveryFailure("unregistered", true);
        }, store);
        assertThat(attempted).containsExactly("stale", "healthy");
        verify(store).removeToken("stale");
        verify(store, never()).removeToken("healthy");
    }

    @Test
    void stopsOnNonTokenSpecificPermanentFailure() {
        var store = mock(PushTokenStore.class);
        assertThatThrownBy(() -> FirebaseMessagingDelivery.deliverTokens(List.of("first", "second"), token -> {
            throw new FcmPermanentDeliveryFailure("request rejected");
        }, store)).isInstanceOf(FcmPermanentDeliveryFailure.class);
        verifyNoInteractions(store);
    }
}
