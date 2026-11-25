package com.tutornet.profile.adapter.out.http;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.net.URI;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "identity.transport", havingValue = "rest", matchIfMissing = true)
public class HttpIdentityClient implements IdentityClient {
    private final RestClient http;
    private final String base, client, secret;

    public HttpIdentityClient(
            @Qualifier("platformRestClient") RestClient http,
            @Value("${identity.base-url}") String base,
            @Value("${identity.client-id}") String client,
            @Value("${identity.client-secret}") String secret) {
        this.http = http;
        this.base = validateBaseUrl(base);
        this.client = requireCredential(client, "identity.client-id");
        this.secret = requireCredential(secret, "identity.client-secret");
    }

    public AccessContext fetch(UUID id) {
        try {
            return http.get()
                    .uri(base + "/internal/v1/users/" + id + "/access-context")
                    .headers(h -> h.setBasicAuth(client, secret))
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() == 404) return new AccessContext(id, Set.of(), false, 0L);
                        if (response.getStatusCode().value() != 200) throw unavailable();
                        var c = response.bodyTo(AccessContext.class);
                        if (c == null
                                || !id.equals(c.userId())
                                || c.roles() == null
                                || c.roles().contains(null)
                                || c.accountEnabled() == null
                                || c.version() == null) throw unavailable();
                        return c;
                    });
        } catch (Exception e) {
            throw unavailable();
        }
    }

    private ApiException unavailable() {
        return new ApiException(503, "DEPENDENCY_UNAVAILABLE", "Identity is unavailable");
    }

    private static String validateBaseUrl(String value) {
        URI uri = URI.create(requireCredential(value, "identity.base-url").replaceAll("/+$", ""));
        if (uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme())
                        || isLoopback(uri.getHost()) && "http".equalsIgnoreCase(uri.getScheme())))
            throw new IllegalArgumentException(
                    "identity.base-url must use HTTPS (HTTP is allowed only for loopback) without embedded credentials");
        return uri.toString();
    }

    private static boolean isLoopback(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "[::1]".equals(host)
                || "::1".equals(host);
    }

    private static String requireCredential(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(name + " is required");
        return value;
    }
}
