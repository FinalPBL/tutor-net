package com.tutornet.identity.adapter.out.security;

import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.domain.EncodedPassword;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

public final class IdentityPasswordHasher implements PasswordHasher {
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(12);
    private final String dummy = encoder.encode("dummy password for timing only");

    @Override
    public String encode(String raw) {
        return encoder.encode(raw);
    }

    @Override
    public boolean matches(String raw, String hash) {
        return encoder.matches(raw, EncodedPassword.bcrypt(hash).hash());
    }

    @Override
    public void dummyCheck(String candidate) {
        encoder.matches(candidate, dummy);
    }
}
