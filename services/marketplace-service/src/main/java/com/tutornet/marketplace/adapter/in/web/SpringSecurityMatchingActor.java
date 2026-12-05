package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.application.port.out.MatchingActorPort;
import com.tutornet.marketplace.application.usecase.MatchingDependencyUnavailableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SpringSecurityMatchingActor implements MatchingActorPort {
    @Override
    public String learnerBearerToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new MatchingDependencyUnavailableException("authenticated session");
        }
        boolean learner = authentication.getAuthorities().stream().anyMatch(a ->
                "ROLE_LEARNER".equals(a.getAuthority()) || "LEARNER".equals(a.getAuthority()));
        if (!learner) throw new AccessDeniedException("LEARNER role is required for matching recommendations");
        return "Bearer " + jwt.getToken().getTokenValue();
    }
}
