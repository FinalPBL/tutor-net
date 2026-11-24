package com.tutornet.notification.platform.web.error;

public class PreconditionFailedException extends RuntimeException {
    public PreconditionFailedException() {
        super();
    }

    public PreconditionFailedException(String message) {
        super(message);
    }
}
