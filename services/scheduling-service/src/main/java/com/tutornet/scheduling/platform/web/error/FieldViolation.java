package com.tutornet.scheduling.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
