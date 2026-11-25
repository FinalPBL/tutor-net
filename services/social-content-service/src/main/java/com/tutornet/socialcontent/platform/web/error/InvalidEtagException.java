package com.tutornet.socialcontent.platform.web.error;

public class InvalidEtagException extends RuntimeException {
    public InvalidEtagException(String message) {
        super(message);
    }
}
