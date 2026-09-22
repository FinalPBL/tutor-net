package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public final class MergePatch {
    private MergePatch() {}

    public static void allowed(JsonNode patch, String... fields) {
        if (patch == null || !patch.isObject())
            throw new ApiException(400, "MALFORMED_REQUEST", "Patch must be an object");
        Set<String> allowed = Set.of(fields);
        patch.propertyNames().forEach(f -> {
            if (!allowed.contains(f)) throw ApiException.invalid(f, "Unknown or read-only field");
        });
    }

    public static String text(JsonNode patch, String f, int max) {
        JsonNode n = patch.get(f);
        if (n == null || n.isNull()) return null;
        if (!n.isString()) throw ApiException.invalid(f, "Must be a string or null");
        String value = n.asString().strip();
        if (value.isBlank() || value.codePointCount(0, value.length()) > max)
            throw ApiException.invalid(f, "Blank or too long");
        return value;
    }

    public static Integer years(JsonNode patch) {
        JsonNode n = patch.get("experienceYears");
        if (n == null || n.isNull()) return null;
        if (!n.isIntegralNumber() || !n.canConvertToInt() || n.intValue() < 0)
            throw ApiException.invalid("experienceYears", "Must be an integer >= 0 or null");
        return n.intValue();
    }

    public static UUID uuid(JsonNode patch, String field) {
        String value = text(patch, field, 36);
        if (value == null) return null;
        try {
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException();
            return id;
        } catch (IllegalArgumentException e) {
            throw ApiException.invalid(field, "Invalid UUID");
        }
    }
}
