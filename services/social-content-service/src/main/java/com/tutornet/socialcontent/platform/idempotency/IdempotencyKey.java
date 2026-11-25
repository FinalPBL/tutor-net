package com.tutornet.socialcontent.platform.idempotency;

public record IdempotencyKey(String value) {
    public IdempotencyKey {
        if (value == null || value.isBlank() || value.length() > 128 || !value.matches("[A-Za-z0-9._:-]+"))
            throw new IllegalArgumentException("Invalid Idempotency-Key");
    }
}
