package com.tutornet.identity.application.port.out;

/** External delivery; called only after the business transaction commits. */
public interface IdentityMailTransport {
    void send(String email, String purpose, String token);
}
