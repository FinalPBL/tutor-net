package com.tutornet.identity.identity.domain;

import static com.tutornet.identity.identity.domain.InvalidPasswordException.Reason.*;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/** Shared NFC preparation; the minimum length applies only when setting a new password. */
public final class PasswordPolicy {
    private static final int MIN_CODE_POINTS = 15;
    private static final int MAX_UTF8_BYTES = 72;

    private PasswordPolicy() {}

    public static String validateNewPassword(String raw) {
        String normalized = prepare(raw);
        if (normalized.codePointCount(0, normalized.length()) < MIN_CODE_POINTS) {
            throw new InvalidPasswordException(TOO_SHORT);
        }
        checkByteLength(normalized);
        return normalized;
    }

    public static String prepareVerificationCandidate(String candidate) {
        String normalized = prepare(candidate);
        checkByteLength(normalized);
        return normalized;
    }

    private static String prepare(String raw) {
        if (raw == null) {
            throw new InvalidPasswordException(NULL);
        }
        for (int i = 0; i < raw.length(); i++) {
            char character = raw.charAt(i);
            if (Character.isHighSurrogate(character)) {
                if (i + 1 >= raw.length() || !Character.isLowSurrogate(raw.charAt(i + 1))) {
                    throw new InvalidPasswordException(MALFORMED_UNICODE);
                }
                i++;
            } else if (Character.isLowSurrogate(character)) {
                throw new InvalidPasswordException(MALFORMED_UNICODE);
            }
        }
        if (raw.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidPasswordException(CONTROL_CHARACTER);
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFC);
        if (normalized.codePoints().allMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp))) {
            throw new InvalidPasswordException(WHITESPACE_ONLY);
        }
        return normalized;
    }

    private static void checkByteLength(String normalized) {
        if (normalized.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            throw new InvalidPasswordException(TOO_LONG);
        }
    }
}
