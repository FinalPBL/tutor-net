package com.company.microservice.platform.web.error;

public record FieldViolation(String field, String code, String message) {}
