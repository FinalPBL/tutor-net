package com.tutornet.identity.adapter.out.security;

import com.tutornet.identity.application.port.out.GoogleIdentity;
import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.domain.EmailIdentifierNormalizer;
import java.time.Clock;
import java.util.Set;
import org.springframework.security.oauth2.jwt.JwtDecoder;

public final class GoogleIdTokenVerifier implements GoogleIdentity {
    private final JwtDecoder decoder;
    private final Set<String> clients;
    private final Clock clock;

    public GoogleIdTokenVerifier(JwtDecoder decoder, Set<String> clients, Clock clock) {
        this.decoder = decoder;
        this.clients = Set.copyOf(clients);
        this.clock = clock;
    }

    public Proof verify(String raw) {
        if (clients.isEmpty()) throw new AuthFailure(AuthFailure.Code.GOOGLE_UNAVAILABLE);
        try {
            var jwt = decoder.decode(raw);
            String issuer = jwt.getClaimAsString("iss"), subject = jwt.getSubject(), azp = jwt.getClaimAsString("azp");
            if (!Set.of("accounts.google.com", "https://accounts.google.com").contains(issuer)
                    || jwt.getAudience().stream().noneMatch(clients::contains)
                    || (jwt.getAudience().size() > 1 && azp == null)
                    || (azp != null && !clients.contains(azp))
                    || jwt.getExpiresAt() == null
                    || !jwt.getExpiresAt().isAfter(clock.instant())
                    || jwt.getIssuedAt() == null
                    || jwt.getIssuedAt().isAfter(clock.instant())
                    || subject == null
                    || subject.isBlank()
                    || subject.length() > 255
                    || !Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")))
                throw new IllegalArgumentException();
            String email = EmailIdentifierNormalizer.normalize(jwt.getClaimAsString("email"))
                    .normalized();
            String hd = jwt.getClaimAsString("hd");
            return new Proof(subject, email, email.endsWith("@gmail.com") || (hd != null && !hd.isBlank()));
        } catch (org.springframework.security.oauth2.jwt.BadJwtException e) {
            throw new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED);
        } catch (org.springframework.security.oauth2.jwt.JwtException e) {
            throw new AuthFailure(AuthFailure.Code.GOOGLE_UNAVAILABLE);
        } catch (RuntimeException e) {
            throw new AuthFailure(AuthFailure.Code.AUTHENTICATION_FAILED);
        }
    }
}
