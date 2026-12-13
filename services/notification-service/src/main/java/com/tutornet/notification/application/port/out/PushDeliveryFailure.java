package com.tutornet.notification.application.port.out;

/** Classified delivery failure contract; adapters expose retryability without leaking provider details. */
public abstract class PushDeliveryFailure extends RuntimeException {
    private final boolean retryable;

    protected PushDeliveryFailure(String message, Throwable cause, boolean retryable) {
        super(message, cause);
        this.retryable = retryable;
    }

    protected PushDeliveryFailure(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public final boolean retryable() {
        return retryable;
    }
}
