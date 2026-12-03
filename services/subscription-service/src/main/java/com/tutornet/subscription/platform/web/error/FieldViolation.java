package com.tutornet.subscription.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
