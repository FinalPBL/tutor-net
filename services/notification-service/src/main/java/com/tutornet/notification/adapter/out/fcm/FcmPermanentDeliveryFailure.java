package com.tutornet.notification.adapter.out.fcm;

import com.tutornet.notification.application.port.out.PushDeliveryFailure;

/** A permanent Firebase request rejection; token-specific failures can be cleaned up safely. */
public final class FcmPermanentDeliveryFailure extends PushDeliveryFailure {
    private final boolean tokenSpecific;

    public FcmPermanentDeliveryFailure(String message) {
        this(message, false);
    }

    public FcmPermanentDeliveryFailure(String message, boolean tokenSpecific) {
        super(message, false);
        this.tokenSpecific = tokenSpecific;
    }

    public boolean tokenSpecific() {
        return tokenSpecific;
    }
}
