package com.tutornet.identity.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class IdentitySigningKeyConfigurationTest {
    @Test
    void loadsPkcs8AndX509KeysSuppliedAsInlinePem() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        IdentityAuthProperties properties = new IdentityAuthProperties(
                "https://identity.example.test",
                "tutornet-api",
                "identity-test",
                pem("PRIVATE KEY", pair.getPrivate().getEncoded(), true),
                pem("PUBLIC KEY", pair.getPublic().getEncoded(), true),
                "identity@example.test",
                "https://app.example.test/verify",
                "https://app.example.test/reset",
                Duration.ofMinutes(10),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(15),
                Duration.ofMinutes(30));

        RSAKey key = new IdentityAuthenticationConfiguration().identitySigningKey(properties);

        assertThat(key.toRSAPublicKey().getModulus()).isEqualTo(((RSAPublicKey) pair.getPublic()).getModulus());
        assertThat(key.toRSAPrivateKey().getModulus()).isEqualTo(((RSAPrivateKey) pair.getPrivate()).getModulus());
    }

    @Test
    void rejectsMalformedInlinePemWithoutEchoingCredentialOrCause() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        String malformed = "-----BEGIN PRIVATE KEY-----\\nnot-a-key\\n-----END PRIVATE KEY-----";
        IdentityAuthProperties properties = new IdentityAuthProperties(
                "https://identity.example.test",
                "tutornet-api",
                "identity-test",
                malformed,
                pem("PUBLIC KEY", pair.getPublic().getEncoded(), true),
                "identity@example.test",
                "https://app.example.test/verify",
                "https://app.example.test/reset",
                Duration.ofMinutes(10),
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(15),
                Duration.ofMinutes(30));

        assertThatThrownBy(() -> new IdentityAuthenticationConfiguration().identitySigningKey(properties))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid inline PRIVATE KEY PEM")
                .hasNoCause();
    }

    private static String pem(String label, byte[] encoded, boolean escapedNewlines) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(encoded);
        String value = "-----BEGIN " + label + "-----\n" + body + "\n-----END " + label + "-----\n";
        return escapedNewlines ? value.replace("\n", "\\n") : value;
    }
}
