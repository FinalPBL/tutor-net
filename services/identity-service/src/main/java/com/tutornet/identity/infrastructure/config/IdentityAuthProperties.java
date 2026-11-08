package com.tutornet.identity.infrastructure.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.bind.DefaultValue;

public record IdentityAuthProperties(
        String issuer,
        String audience,
        String keyId,
        String privateKey,
        String publicKey,
        String mailFrom,
        String verificationUrl,
        String resetUrl,
        @DefaultValue("10m") Duration accessTtl,
        @DefaultValue("30d") Duration refreshTtl,
        @DefaultValue("24h") Duration verificationTtl,
        @DefaultValue("15m") Duration resetTtl,
        @DefaultValue("30m") Duration emailChangeTtl) {
    public IdentityAuthProperties {
        for (String value :
                new String[] {issuer, audience, keyId, privateKey, publicKey, mailFrom, verificationUrl, resetUrl})
            if (value == null || value.isBlank())
                throw new IllegalArgumentException(
                        "All identity.auth key, issuer, audience and mail settings are required");
        for (Duration ttl : new Duration[] {accessTtl, refreshTtl, verificationTtl, resetTtl, emailChangeTtl})
            if (ttl == null || ttl.isZero() || ttl.isNegative() || ttl.getNano() != 0 || ttl.toSeconds() < 1)
                throw new IllegalArgumentException("Token lifetimes must be positive whole seconds");
        if (accessTtl.compareTo(Duration.ofMinutes(15)) > 0 || refreshTtl.compareTo(accessTtl) <= 0)
            throw new IllegalArgumentException("Access TTL must be <=15m and less than refresh TTL");
        for (String value : new String[] {issuer, verificationUrl, resetUrl}) {
            URI uri = URI.create(value);
            boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            if (uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || uri.getQuery() != null
                    || !("https".equals(uri.getScheme()) || (local && "http".equals(uri.getScheme()))))
                throw new IllegalArgumentException(
                        "Identity URLs require HTTPS (HTTP allowed only on loopback) and no query/fragment");
        }
    }
}
