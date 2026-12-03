package com.tutornet.identity.application.port.in;

import java.util.List;
import java.util.UUID;

public interface AuthOperations {
    void register(String email);

    Registration completeRegistration(String token, String password);

    Tokens login(String email, String password);

    Tokens refresh(String refreshToken);

    void logout(String refreshToken);

    void requestVerification(String email);

    void verify(String token);

    void requestReset(String email);

    void reset(String token, String password);

    int purgeExpiredTokens();

    UserView me(UUID userId);

    record UserView(UUID userId, String email, List<String> roles) {}

    record Registration(UUID userId, UUID accountId) {}

    record Tokens(String accessToken, String refreshToken, String tokenType, long expiresIn) {
        @Override
        public String toString() {
            return "Tokens[REDACTED]";
        }
    }
}
