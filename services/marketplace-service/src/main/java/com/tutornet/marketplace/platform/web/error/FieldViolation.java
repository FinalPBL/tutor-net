package com.tutornet.marketplace.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
