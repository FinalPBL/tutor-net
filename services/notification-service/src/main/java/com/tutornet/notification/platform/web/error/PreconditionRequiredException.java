package com.tutornet.notification.platform.web.error;

public class PreconditionRequiredException extends RuntimeException {
    public PreconditionRequiredException() {
        super();
    }

    public PreconditionRequiredException(String message) {
        super(message);
    }
}
