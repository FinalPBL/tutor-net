package com.tutornet.socialgraph.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
