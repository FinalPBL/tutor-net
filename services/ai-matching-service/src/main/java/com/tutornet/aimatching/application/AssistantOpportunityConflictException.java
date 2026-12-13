package com.tutornet.aimatching.application;

public class AssistantOpportunityConflictException extends RuntimeException {
    public AssistantOpportunityConflictException(String message) {
        super(message);
    }

    public int statusCode() {
        return 409;
    }

    public String code() {
        return "CONFLICT";
    }
}
