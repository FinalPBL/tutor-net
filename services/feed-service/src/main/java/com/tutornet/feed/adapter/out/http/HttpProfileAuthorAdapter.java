package com.tutornet.feed.adapter.out.http;

import com.tutornet.feed.application.port.out.ProfileAuthorPort;
import com.tutornet.feed.platform.httpclient.RemoteServiceException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "feed.integration.profile-base-url")
public class HttpProfileAuthorAdapter implements ProfileAuthorPort {
    private final RestClient client;

    public HttpProfileAuthorAdapter(
            @Qualifier("platformRestClient") RestClient client,
            @Value("${feed.integration.profile-base-url}") String baseUrl,
            @Value("${feed.integration.profile-token}") String token) {
        if (token.isBlank()) throw new IllegalArgumentException("Profile service token is required");
        this.client = client.mutate()
                .baseUrl(baseUrl)
                .defaultHeaders(headers -> headers.setBearerAuth(token))
                .build();
    }

    @Override
    public Optional<Author> find(UUID userId) {
        try {
            return Optional.ofNullable(client.get()
                    .uri("/internal/v1/profiles/{userId}/feed-author", userId)
                    .retrieve()
                    .body(Author.class));
        } catch (RemoteServiceException failure) {
            if (failure.status().value() != 404) throw failure;
            return Optional.empty();
        }
    }
}
