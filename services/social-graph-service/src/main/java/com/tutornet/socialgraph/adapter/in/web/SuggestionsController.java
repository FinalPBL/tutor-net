package com.tutornet.socialgraph.adapter.in.web;

import com.tutornet.socialgraph.application.port.in.SuggestionsPort;
import com.tutornet.socialgraph.application.port.in.SuggestionsPort.Suggestion;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class SuggestionsController {
    private final SuggestionsPort suggestions;

    public SuggestionsController(SuggestionsPort suggestions) {
        this.suggestions = suggestions;
    }

    @GetMapping("/api/v1/me/suggestions")
    public List<Suggestion> suggest(@AuthenticationPrincipal Jwt jwt) {
        try {
            return suggestions.suggest(UUID.fromString(jwt.getSubject()));
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Authenticated user identity is not a UUID.", ex);
        }
    }
}
