package com.tutornet.identity.adapter.out.mail;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Version 1: 12-byte random nonce followed by AES-256-GCM ciphertext/tag, bound to row ID. */
public final class IdentityMailCipher {
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public IdentityMailCipher(String base64Key) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Key);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Identity mail key must be base64");
        }
        if (bytes.length != 32) throw new IllegalArgumentException("Identity mail key must contain 32 random bytes");
        key = new SecretKeySpec(bytes, "AES");
    }

    public byte[] encrypt(UUID id, byte[] clear) {
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, id, nonce, clear);
        return ByteBuffer.allocate(1 + nonce.length + encrypted.length)
                .put((byte) 1)
                .put(nonce)
                .put(encrypted)
                .array();
    }

    public byte[] decrypt(UUID id, byte[] payload) {
        if (payload.length < 29 || payload[0] != 1)
            throw new IllegalArgumentException("Invalid encrypted mail payload");
        ByteBuffer bytes = ByteBuffer.wrap(payload, 1, payload.length - 1);
        byte[] nonce = new byte[12];
        bytes.get(nonce);
        byte[] encrypted = new byte[bytes.remaining()];
        bytes.get(encrypted);
        return crypt(Cipher.DECRYPT_MODE, id, nonce, encrypted);
    }

    private byte[] crypt(int mode, UUID id, byte[] nonce, byte[] input) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(id.toString().getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Identity mail encryption/decryption failed");
        }
    }
}
