package com.tutornet.identity.application.port.out;

import com.tutornet.identity.identity.domain.EncodedPassword;

/** Password hashing technology; normalization and password policy belong to the application. */
public interface PasswordHasher {
    EncodedPassword encode(String normalizedPassword);

    boolean matches(String normalizedPassword, EncodedPassword encodedPassword);
}
