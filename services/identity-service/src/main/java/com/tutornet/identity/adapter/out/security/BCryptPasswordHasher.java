package com.tutornet.identity.adapter.out.security;

import com.tutornet.identity.application.port.out.PasswordHasher;
import com.tutornet.identity.identity.domain.EncodedPassword;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** BCrypt implementation of the hashing port; password policy is enforced by the use case. */
public final class BCryptPasswordHasher implements PasswordHasher {
    private static final int BCRYPT_STRENGTH = 12;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(BCRYPT_STRENGTH);

    @Override
    public EncodedPassword encode(String normalizedPassword) {
        return EncodedPassword.bcrypt(encoder.encode(normalizedPassword));
    }

    @Override
    public boolean matches(String normalizedPassword, EncodedPassword encodedPassword) {
        return encoder.matches(normalizedPassword, encodedPassword.hash());
    }
}
