package com.tutornet.profile.adapter.out.http;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class HttpIdentityClient implements IdentityClient {
    private final RestClient http;
    private final String base, client, secret;

    public HttpIdentityClient(
            @Qualifier("platformRestClient") RestClient http,
            @Value("${identity.base-url}") String base,
            @Value("${identity.client-id}") String client,
            @Value("${identity.client-secret}") String secret) {
        this.http = http;
        this.base = base;
        this.client = client;
        this.secret = secret;
    }

    public AccessContext fetch(UUID id) {
        try {
            var token = http.post()
                    .uri(base + "/oauth2/token")
                    .headers(h -> h.setBasicAuth(client, secret))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body("grant_type=client_credentials&scope=identity.users.access-context.read")
                    .retrieve()
                    .body(Map.class);
            if (token == null || !(token.get("access_token") instanceof String value) || value.isBlank())
                throw unavailable();
            return http.get()
                    .uri(base + "/internal/v1/users/" + id + "/access-context")
                    .headers(h -> h.setBearerAuth(value))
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
}
