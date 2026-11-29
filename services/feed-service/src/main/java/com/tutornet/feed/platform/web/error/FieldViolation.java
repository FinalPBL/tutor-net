package com.tutornet.feed.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
