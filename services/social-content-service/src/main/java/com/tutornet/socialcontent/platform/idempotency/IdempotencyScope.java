package com.tutornet.socialcontent.platform.idempotency;

/**
 * Server-derived namespace for a client idempotency key.
 *
 * <p>Records are unique per operation, caller, and supplied key rather than globally per key.
 */
public record IdempotencyScope(String operation, String caller, IdempotencyKey key) {
    public IdempotencyScope {
        require(operation, "operation");
        require(caller, "caller");
        if (key == null) {
            throw new IllegalArgumentException("Idempotency key is required");
        }
    }

    private static void require(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 160) {
            throw new IllegalArgumentException("Invalid idempotency " + name + " scope");
        }
    }
}
