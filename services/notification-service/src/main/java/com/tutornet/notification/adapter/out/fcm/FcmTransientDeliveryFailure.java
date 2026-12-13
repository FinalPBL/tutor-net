package com.tutornet.notification.adapter.out.fcm;

import com.tutornet.notification.application.port.out.PushDeliveryFailure;

/** A transient Firebase authentication, transport, throttling, or server failure. */
public final class FcmTransientDeliveryFailure extends PushDeliveryFailure {
    public FcmTransientDeliveryFailure(String message) {
        super(message, true);
    }

    public FcmTransientDeliveryFailure(String message, Throwable cause) {
        super(message, cause, true);
    }
}
