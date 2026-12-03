package com.tutornet.socialcontent.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LogSanitizerTest {
    private final LogSanitizer sanitizer = new LogSanitizer();

    @Test
    void stripsControlCharactersAndMasksSensitiveKeys() {
        assertThat(sanitizer.sanitizeText("safe\r\nforged", 100)).isEqualTo("safe  forged");
        assertThat(sanitizer.sanitizeMetadata(Map.of("token", "secret", "screen", "profile")))
                .containsEntry("token", "***")
                .containsEntry("screen", "profile");
    }

    @Test
    void masksKeyNormalizationVariants() {
        Map<String, Object> input = Map.of(
                "user_password", "p123",
                "auth-token", "t123",
                "Access.Token", "t456",
                "CLIENT_SECRET", "s123",
                "set-cookie", "c123",
                "API_KEY", "k123");
        Map<String, Object> sanitized = sanitizer.sanitizeMetadata(input);
        assertThat(sanitized)
                .containsEntry("user_password", "***")
                .containsEntry("auth-token", "***")
                .containsEntry("Access.Token", "***")
                .containsEntry("CLIENT_SECRET", "***")
                .containsEntry("set-cookie", "***")
                .containsEntry("API_KEY", "***");
    }

    @Test
    void sanitizesNestedMapsAndMasksSensitiveKeysInNestedLevels() {
        Map<String, Object> nestedMap = Map.of("user_password", "secret", "safe_field", "hello");
        Map<String, Object> rootMap = Map.of("details", nestedMap);

        Map<String, Object> result = sanitizer.sanitizeMetadata(rootMap);
        @SuppressWarnings("unchecked")
        Map<String, Object> sanitizedNested = (Map<String, Object>) result.get("details");
        assertThat(sanitizedNested).containsEntry("user_password", "***").containsEntry("safe_field", "hello");
    }

    @Test
    void enforcesMaxDepthLimit() {
        // Build map nested 6 levels deep
        Map<String, Object> level6 = Map.of("key6", "val6");
        Map<String, Object> level5 = Map.of("level6", level6);
        Map<String, Object> level4 = Map.of("level5", level5);
        Map<String, Object> level3 = Map.of("level4", level4);
        Map<String, Object> level2 = Map.of("level3", level3);
        Map<String, Object> level1 = Map.of("level2", level2);

        Map<String, Object> result = sanitizer.sanitizeMetadata(level1);

        // Depth 1: level1 -> level2
        // Depth 2: level2 -> level3
        // Depth 3: level3 -> level4
        // Depth 4: level4 -> level5
        // Depth 5: level5 -> level6 is at depth 6 so should exceed MAX_DEPTH
        @SuppressWarnings("unchecked")
        Map<String, Object> r2 = (Map<String, Object>) result.get("level2");
        @SuppressWarnings("unchecked")
        Map<String, Object> r3 = (Map<String, Object>) r2.get("level3");
        @SuppressWarnings("unchecked")
        Map<String, Object> r4 = (Map<String, Object>) r3.get("level4");
        @SuppressWarnings("unchecked")
        Map<String, Object> r5 = (Map<String, Object>) r4.get("level5");

        assertThat(r5.get("level6")).isEqualTo("[MAX_DEPTH_EXCEEDED]");
    }

    @Test
    void sanitizesCRLFAndEnforcesLengthLimits() {
        String longKey = "a".repeat(100);
        String longVal = "b".repeat(2000);
        Map<String, Object> input = Map.of(longKey, longVal, "crlf_key\r\n", "line1\r\nline2");

        Map<String, Object> result = sanitizer.sanitizeMetadata(input);
        String sanitizedLongKey = "a".repeat(64);

        assertThat(result).containsKey(sanitizedLongKey);
        assertThat(result.get(sanitizedLongKey).toString().length()).isEqualTo(1024);
        assertThat(result).containsEntry("crlf_key", "line1  line2");
    }

    @Test
    void handlesNullValuesAndElementsSafely() {
        Map<String, Object> input = new HashMap<>();
        input.put("nullValueKey", null);
        input.put("listWithNull", Arrays.asList("item1", null, "item2"));
        input.put("arrayWithNull", new String[] {"elem1", null});

        Map<String, Object> result = sanitizer.sanitizeMetadata(input);

        assertThat(result).containsKey("nullValueKey");
        assertThat(result.get("nullValueKey")).isNull();

        @SuppressWarnings("unchecked")
        List<Object> sanitizedList = (List<Object>) result.get("listWithNull");
        assertThat(sanitizedList).containsExactly("item1", null, "item2");

        @SuppressWarnings("unchecked")
        List<Object> sanitizedArray = (List<Object>) result.get("arrayWithNull");
        assertThat(sanitizedArray).containsExactly("elem1", null);
    }
}
