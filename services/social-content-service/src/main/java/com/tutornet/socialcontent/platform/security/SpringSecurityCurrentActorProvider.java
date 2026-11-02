package com.tutornet.socialcontent.platform.security;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SpringSecurityCurrentActorProvider implements CurrentActorProvider {
    @Override
    public CurrentActor current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return new CurrentActor(null, Set.of(), false);
        var authorities = auth.getAuthorities().stream().map(Object::toString).collect(Collectors.toSet());
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            Object roles = jwtAuth.getToken().getClaims().get("roles");
            if (roles instanceof java.util.Collection<?> values) {
                values.stream()
                        .map(Object::toString)
                        .map(role -> role.toUpperCase(Locale.ROOT))
                        .forEach(role -> {
                            authorities.add("ROLE_" + role);
                            authorities.add("SCOPE_" + role.toLowerCase(Locale.ROOT));
                        });
            }
        }
        return new CurrentActor(auth.getName(), authorities, true);
    }
}
