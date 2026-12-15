package com.tutornet.search.adapter.out.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.domain.SearchCriteria;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class SnapshotCursor {
    private static final String VERSION = "v1.";
    private static final int NONCE_BYTES = 12;
    private static final int MAX_LENGTH = 6000;
    private final ObjectMapper json;
    private final SecretKeySpec key;

    SnapshotCursor(ObjectMapper json, String configuredKey) {
        byte[] bytes = Base64.getDecoder().decode(configuredKey);
        if (bytes.length != 32) throw new IllegalArgumentException("Search snapshot requires a 32-byte key");
        this.key = new SecretKeySpec(bytes, "AES");
        this.json = json;
    }

    String encode(State state, UUID actor, SearchCriteria criteria) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            bind(cipher, actor, criteria);
            byte[] encrypted = cipher.doFinal(json.writeValueAsBytes(state));
            byte[] data = Arrays.copyOf(cipher.getIV(), NONCE_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, data, NONCE_BYTES, encrypted.length);
            String token = VERSION + Base64.getUrlEncoder().withoutPadding().encodeToString(data);
            if (token.length() > MAX_LENGTH) throw SearchFailure.unavailable("SEARCH_CURSOR_UNAVAILABLE");
            return token;
        } catch (GeneralSecurityException | IOException failure) {
            throw SearchFailure.unavailable("SEARCH_CURSOR_UNAVAILABLE");
        }
    }

    State decode(String token, UUID actor, SearchCriteria criteria) {
        try {
            if (token.length() > MAX_LENGTH || !token.startsWith(VERSION)) throw invalid();
            byte[] data = Base64.getUrlDecoder().decode(token.substring(VERSION.length()));
            if (data.length <= NONCE_BYTES + 16) throw invalid();
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, data, 0, NONCE_BYTES));
            bind(cipher, actor, criteria);
            return json.readValue(cipher.doFinal(data, NONCE_BYTES, data.length - NONCE_BYTES), State.class);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException failure) {
            throw invalid();
        }
    }

    private void bind(Cipher cipher, UUID actor, SearchCriteria criteria) throws IOException {
        cipher.updateAAD(("tutor-snapshot:" + VERSION + actor).getBytes(StandardCharsets.UTF_8));
        cipher.updateAAD(json.writeValueAsBytes(criteria));
    }

    private static SearchFailure invalid() {
        return new SearchFailure(400, "SEARCH_CURSOR_INVALID", "Invalid cursor for this learner or query");
    }

    record State(String pit, String lastId, long lastShard, long seen, long total, long expiresAt) {}
}
