package com.tutornet.notification.platform.web.error;

public class InvalidEtagException extends RuntimeException {
    public InvalidEtagException(String message) {
        super(message);
    }
}
