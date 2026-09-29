package com.tutornet.skill.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
