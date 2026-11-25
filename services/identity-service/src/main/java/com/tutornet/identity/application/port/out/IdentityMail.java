package com.tutornet.identity.application.port.out;

public interface IdentityMail {
    void send(String email, String purpose, String token);
}
