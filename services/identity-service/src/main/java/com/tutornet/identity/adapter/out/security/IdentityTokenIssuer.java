package com.tutornet.identity.adapter.out.security;

import com.tutornet.identity.application.port.out.AuthTokens;
import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.domain.IdentityAccount;
import com.tutornet.identity.platform.id.IdGenerator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

public final class IdentityTokenIssuer implements AuthTokens {
    private final SecureRandom random = new SecureRandom();
    private final JwtEncoder encoder;
    private final IdGenerator ids;
    private final String issuer, audience, kid;
    private final Duration accessTtl;

    public IdentityTokenIssuer(
            JwtEncoder encoder, IdGenerator ids, String issuer, String audience, String kid, Duration accessTtl) {
        this.encoder = encoder;
        this.ids = ids;
        this.issuer = issuer;
        this.audience = audience;
        this.kid = kid;
        this.accessTtl = accessTtl;
    }

    @Override
    public String opaque() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Override
    public String hash(String raw) {
        if (raw == null || !raw.matches("[A-Za-z0-9_-]{43}")) throw new AuthFailure(AuthFailure.Code.INVALID_TOKEN);
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public UUID familyId() {
        return ids.nextId();
    }

    @Override
    public String access(IdentityAccount a, UUID family, Instant now) {
        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .subject(a.userId().toString())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plus(accessTtl))
                .id(ids.nextId().toString())
                .claim("sid", family.toString())
                .claim("auth_version", a.authVersion())
                .claim("roles", a.roles());
        if (a.roles().contains("LEARNER")) {
            claims.claim("scope", "ai.assistant.recommend");
        }
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256)
                                .keyId(kid)
                                .type("at+jwt")
                                .build(),
                        claims.build()))
                .getTokenValue();
    }
}
