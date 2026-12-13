package com.tutornet.aimatching.application;

public class AssistantAuthenticationRequiredException extends RuntimeException {
    public AssistantAuthenticationRequiredException(String message) {
        super(message);
    }

    public int statusCode() {
        return 401;
    }

    public String code() {
        return "UNAUTHORIZED";
    }
}
