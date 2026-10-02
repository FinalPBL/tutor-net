package com.tutornet.identity.identity.domain;

import java.util.regex.Pattern;

/** A validated encoded value, never a raw password. */
public final class EncodedPassword {
    // Final salt/digest characters also validate unused base64 bits.
    private static final Pattern BCRYPT_HASH = Pattern.compile(
            "\\$2[aby]?\\$(?:0[4-9]|[12][0-9]|3[01])\\$[./A-Za-z0-9]{21}[.Oeu][./A-Za-z0-9]{30}[.CGKOSWaeimquy26]");

    private final String hash;

    private EncodedPassword(String hash) {
        this.hash = hash;
    }

    /** Wraps an existing BCrypt hash; new passwords must first pass the application policy. */
    public static EncodedPassword bcrypt(String hash) {
        if (hash == null || !BCRYPT_HASH.matcher(hash).matches()) {
            throw new IllegalArgumentException("Invalid encoded password");
        }
        return new EncodedPassword(hash);
    }

    public String hash() {
        return hash;
    }

    public PasswordAlgorithm algorithm() {
        return PasswordAlgorithm.BCRYPT;
    }

    @Override
    public String toString() {
        return "EncodedPassword[algorithm=BCRYPT, hash=REDACTED]";
    }
}
