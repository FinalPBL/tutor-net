package com.tutornet.identity.application.port.in;

import java.util.UUID;

public interface AuthenticateEmail {
    Result authenticate(String email, String password);

    record Result(UUID userId, UUID accountId) {}
}
