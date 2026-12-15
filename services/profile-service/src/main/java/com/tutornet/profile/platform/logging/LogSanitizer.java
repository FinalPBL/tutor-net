package com.tutornet.profile.platform.logging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class LogSanitizer {

    private static final List<String> SENSITIVE_FRAGMENTS = List.of(
            "password",
            "passwd",
            "token",
            "authtoken",
            "accesstoken",
            "refreshtoken",
            "authorization",
            "apikey",
            "secret",
            "clientsecret",
            "credential",
            "credentials",
            "cookie",
            "setcookie");

    private static final int MAX_METADATA_ENTRIES = 20;
    private static final int MAX_KEY_LENGTH = 64;
    private static final int MAX_STRING_LENGTH = 1024;
    private static final int MAX_SCALAR_LENGTH = 256;
    private static final int MAX_DEPTH = 5;
    private static final Pattern SENSITIVE_ASSIGNMENT = Pattern.compile(
            "(?i)\\b(password|passwd|token|access[_-]?token|refresh[_-]?token|auth(?:orization)?|api[_-]?key|client[_-]?secret|secret|credential|cookie)\\b(\\s*[:=]\\s*)(?:Bearer\\s+[^\\s,;]+|\"[^\"]*\"|'[^']*'|[^\\s,;]+)");
    private static final Pattern BEARER_CREDENTIAL = Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9._~+/-]+=*");
    private static final Pattern JWT_CREDENTIAL = Pattern.compile(
            "(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+(?![A-Za-z0-9_-])");

    public String sanitize(String input) {
        return sanitizeText(input, MAX_STRING_LENGTH);
    }

    public String sanitizeHeader(String name, String value) {
        if (name != null && isSensitiveKey(normalizeKey(name))) {
            return "***";
        }
        return sanitizeText(value, MAX_STRING_LENGTH);
    }

    public String sanitizeText(String input, int maxLength) {
        if (input == null) return null;
        String clean = input.replaceAll("[\r\n\u0000-\u001F\u007F]", " ").strip();
        clean = SENSITIVE_ASSIGNMENT.matcher(clean).replaceAll("$1$2***");
        clean = BEARER_CREDENTIAL.matcher(clean).replaceAll("Bearer ***");
        clean = JWT_CREDENTIAL.matcher(clean).replaceAll("***");
        return clean.length() <= maxLength ? clean : clean.substring(0, maxLength);
    }

    public Map<String, Object> sanitizeMetadata(Map<String, Object> input) {
        return sanitizeMap(input, 1);
    }

    private Map<String, Object> sanitizeMap(Map<?, ?> input, int currentDepth) {
        if (input == null || input.isEmpty()) return Map.of();
        Map<String, Object> result = new LinkedHashMap<>();
        int count = 0;
        for (Map.Entry<?, ?> entry : input.entrySet()) {
            if (count++ >= MAX_METADATA_ENTRIES) break;
            Object rawKeyObj = entry.getKey();
            if (rawKeyObj == null) continue;
            String rawKey = rawKeyObj.toString();
            if (rawKey.isBlank()) continue;

            String key = sanitizeText(rawKey, MAX_KEY_LENGTH);
            String normalized = normalizeKey(key);
            Object value = entry.getValue();

            if (isSensitiveKey(normalized)) {
                result.put(key, "***");
            } else {
                result.put(key, sanitizeValue(value, currentDepth));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private Object sanitizeValue(Object value, int currentDepth) {
        if (value == null) {
            return null;
        }
        if (currentDepth > MAX_DEPTH) {
            return "[MAX_DEPTH_EXCEEDED]";
        }
        if (value instanceof Map<?, ?> mapValue) {
            if (currentDepth >= MAX_DEPTH) {
                return "[MAX_DEPTH_EXCEEDED]";
            }
            return sanitizeMap(mapValue, currentDepth + 1);
        } else if (value instanceof Iterable<?> iterableValue) {
            if (currentDepth >= MAX_DEPTH) {
                return List.of("[MAX_DEPTH_EXCEEDED]");
            }
            return sanitizeCollection(iterableValue, currentDepth + 1);
        } else if (value.getClass().isArray()) {
            if (currentDepth >= MAX_DEPTH) {
                return List.of("[MAX_DEPTH_EXCEEDED]");
            }
            return sanitizeArray(value, currentDepth + 1);
        } else if (value instanceof String text) {
            return sanitizeText(text, MAX_STRING_LENGTH);
        } else if (value instanceof Number || value instanceof Boolean) {
            return value;
        } else {
            return sanitizeText(value.toString(), MAX_SCALAR_LENGTH);
        }
    }

    private List<Object> sanitizeCollection(Iterable<?> iterable, int currentDepth) {
        List<Object> list = new ArrayList<>();
        int count = 0;
        for (Object item : iterable) {
            if (count++ >= MAX_METADATA_ENTRIES) break;
            list.add(sanitizeValue(item, currentDepth));
        }
        return Collections.unmodifiableList(list);
    }

    private List<Object> sanitizeArray(Object array, int currentDepth) {
        List<Object> list = new ArrayList<>();
        int length = java.lang.reflect.Array.getLength(array);
        int count = Math.min(length, MAX_METADATA_ENTRIES);
        for (int i = 0; i < count; i++) {
            Object item = java.lang.reflect.Array.get(array, i);
            list.add(sanitizeValue(item, currentDepth));
        }
        return Collections.unmodifiableList(list);
    }

    private String normalizeKey(String key) {
        if (key == null) return "";
        return key.toLowerCase(Locale.ROOT).replaceAll("[_\\-\\.\\s]", "");
    }

    private boolean isSensitiveKey(String normalizedKey) {
        if (normalizedKey == null || normalizedKey.isBlank()) {
            return false;
        }
        for (String fragment : SENSITIVE_FRAGMENTS) {
            if (normalizedKey.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
