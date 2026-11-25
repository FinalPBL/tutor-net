package com.tutornet.messaging.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
