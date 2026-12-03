package com.tutornet.identity.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdentityMailQueue {
    record Delivery(UUID id, UUID claim, String email, String purpose, String token) {
        @Override
        public String toString() {
            return "Delivery[REDACTED]";
        }
    }

    Optional<Delivery> claim(Instant now);

    void complete(Delivery delivery);

    void retry(Delivery delivery, Instant now);

    void purgeExpired(Instant now);
}
