package com.tutornet.identity.platform.security;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SpringSecurityCurrentActorProvider implements CurrentActorProvider {
    @Override
    public CurrentActor current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null
                || !auth.isAuthenticated()
                || auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
            return new CurrentActor(null, Set.of(), false);
        }
        return new CurrentActor(
                auth.getName(),
                auth.getAuthorities().stream().map(Object::toString).collect(Collectors.toUnmodifiableSet()),
                true);
    }
}
