package com.tutornet.identity.application.port.in;

import java.util.UUID;

public interface RegisterEmail {
    Result register(String email, String password);

    record Result(UUID userId, UUID accountId) {}
}
