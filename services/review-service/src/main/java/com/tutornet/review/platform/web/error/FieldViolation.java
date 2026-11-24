package com.tutornet.review.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
