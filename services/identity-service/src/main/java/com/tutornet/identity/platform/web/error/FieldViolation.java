package com.tutornet.identity.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
