package com.tutornet.notification.application.port.out;

/** FCM acceptance means the provider accepted the request, not that a device displayed it. */
public enum PushDeliveryResult {
    ACCEPTED,
    NO_ACTIVE_DEVICES,
    SUPPRESSED
}
