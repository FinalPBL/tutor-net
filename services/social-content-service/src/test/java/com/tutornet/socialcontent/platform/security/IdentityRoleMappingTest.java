package com.tutornet.socialcontent.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class IdentityRoleMappingTest {
    @Test
    void identityRoleClaimsBecomeSpringRoleAuthorities() {
        Jwt jwt = Jwt.withTokenValue("test")
                .header("typ", "at+jwt")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(30))
                .claim("roles", List.of("LEARNER", "TUTOR"))
                .build();

        var authentication = SecurityConfiguration.rolesConverter().convert(jwt);

        assertThat(authentication.getAuthorities()).extracting(Object::toString).contains("ROLE_LEARNER", "ROLE_TUTOR");
    }

    @Test
    void anonymousAuthenticationIsNotAnAuthenticatedActor() {
        try {
            SecurityContextHolder.getContext()
                    .setAuthentication(new AnonymousAuthenticationToken(
                            "test", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

            CurrentActor actor = new SpringSecurityCurrentActorProvider().current();

            assertThat(actor.authenticated()).isFalse();
            assertThat(actor.id()).isNull();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
