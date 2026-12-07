package com.tutornet.notification.adapter.out.fcm;

/** A permanent Firebase request rejection; token-specific failures can be cleaned up safely. */
public final class FcmPermanentDeliveryFailure extends RuntimeException {
    private final boolean tokenSpecific;

    public FcmPermanentDeliveryFailure(String message) {
        this(message, false);
    }

    public FcmPermanentDeliveryFailure(String message, boolean tokenSpecific) {
        super(message);
        this.tokenSpecific = tokenSpecific;
    }

    public boolean tokenSpecific() {
        return tokenSpecific;
    }
}
