package com.tutornet.search.support;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Ephemeral signing keys owned by the Search tests; no Identity service runs or changes. */
public final class SearchTestIssuer implements AutoCloseable {
    private final RSAKey key;
    private final HttpServer server;
    public final String url;

    public SearchTestIssuer() {
        try {
            key = new RSAKeyGenerator(2048).keyID("search-test-key").generate();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/jwks", exchange -> {
                byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            url = "http://127.0.0.1:" + server.getAddress().getPort();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String token(List<String> roles, String client, String scope, String audience, boolean expired) {
        return token(roles, client, scope, audience, expired, null);
    }

    public String token(
            List<String> roles, String client, String scope, String audience, boolean expired, String type) {
        try {
            Instant now = Instant.now();
            var claims = new JWTClaimsSet.Builder()
                    .issuer(url)
                    .subject(SearchFixtures.TUTOR.toString())
                    .audience(audience)
                    .issueTime(Date.from(now.minusSeconds(10)))
                    .expirationTime(Date.from(now.plusSeconds(expired ? -120 : 600)))
                    .claim("roles", roles)
                    .claim("sid", UUID.randomUUID().toString())
                    .claim("auth_version", 1)
                    .claim("client_id", client)
                    .claim("scope", scope)
                    .build();
            var jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.RS256)
                            .keyID(key.getKeyID())
                            .type(type == null ? null : new JOSEObjectType(type))
                            .build(),
                    claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
