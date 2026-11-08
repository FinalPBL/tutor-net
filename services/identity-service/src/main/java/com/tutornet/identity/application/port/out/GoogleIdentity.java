package com.tutornet.identity.application.port.out;

public interface GoogleIdentity {
    record Proof(String subject, String email, boolean authoritativeEmail) {}

    Proof verify(String idToken);
}
