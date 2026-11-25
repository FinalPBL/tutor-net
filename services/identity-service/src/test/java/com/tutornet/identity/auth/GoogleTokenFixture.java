package com.tutornet.identity.auth;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.tutornet.identity.adapter.out.security.GoogleIdTokenVerifier;
import java.time.*;
import java.util.*;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

final class GoogleTokenFixture {
    static final RSAKey KEY = key();

    static RSAKey key() {
        try {
            return new RSAKeyGenerator(2048).keyID("test-google").generate();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static GoogleIdTokenVerifier verifier() {
        try {
            return new GoogleIdTokenVerifier(
                    NimbusJwtDecoder.withPublicKey(KEY.toRSAPublicKey()).build(),
                    Set.of("test-client"),
                    Clock.systemUTC());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String token(String subject, String email) {
        return token(subject, email, "test-client", "https://accounts.google.com", true, 300, KEY);
    }

    static String token(
            String subject, String email, String audience, String issuer, boolean verified, long seconds, RSAKey key) {
        try {
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(key.getKeyID())
                            .build(),
                    new JWTClaimsSet.Builder()
                            .subject(subject)
                            .issuer(issuer)
                            .audience(audience)
                            .issueTime(Date.from(Instant.now().minusSeconds(1)))
                            .expirationTime(Date.from(Instant.now().plusSeconds(seconds)))
                            .claim("email", email)
                            .claim("email_verified", verified)
                            .build());
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
