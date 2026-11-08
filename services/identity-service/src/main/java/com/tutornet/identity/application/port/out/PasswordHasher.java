package com.tutornet.identity.application.port.out;

public interface PasswordHasher {
    String encode(String normalizedPassword);

    boolean matches(String normalizedPassword, String hash);

    void dummyCheck(String candidate);
}
