package com.tutornet.notification.adapter.out.fcm;

/** A transient Firebase authentication, transport, throttling, or server failure. */
public final class FcmTransientDeliveryFailure extends RuntimeException {
    public FcmTransientDeliveryFailure(String message) {
        super(message);
    }

    public FcmTransientDeliveryFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
