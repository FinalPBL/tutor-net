package com.tutornet.aimatching.application;

public class AssistantAccessDeniedException extends RuntimeException {
    public AssistantAccessDeniedException(String message) {
        super(message);
    }

    public int statusCode() {
        return 403;
    }

    public String code() {
        return "FORBIDDEN";
    }
}
