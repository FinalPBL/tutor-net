package com.tutornet.identity.adapter.out.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Only for randomly generated 256-bit service credentials, never human passwords. */
public final class InternalServiceSecretEncoder implements PasswordEncoder {
    public String encode(CharSequence raw) {
        return "{sha256}" + HexFormat.of().formatHex(digest(raw));
    }

    public boolean matches(CharSequence raw, String encoded) {
        if (raw == null
                || !raw.toString().matches("[A-Za-z0-9_-]{43,128}")
                || encoded == null
                || !encoded.matches("\\{sha256}[0-9a-f]{64}")) return false;
        return MessageDigest.isEqual(digest(raw), HexFormat.of().parseHex(encoded.substring(8)));
    }

    private byte[] digest(CharSequence raw) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(raw.toString().getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
