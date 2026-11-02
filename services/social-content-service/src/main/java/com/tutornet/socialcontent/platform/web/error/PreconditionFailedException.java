package com.tutornet.socialcontent.platform.web.error;

public class PreconditionFailedException extends RuntimeException {
    public PreconditionFailedException() {
        super();
    }

    public PreconditionFailedException(String message) {
        super(message);
    }
}
