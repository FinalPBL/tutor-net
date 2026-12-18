package com.tutornet.review.infrastructure;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "platform.security", name = "mode", havingValue = "JWT")
public class ReviewJwtConfiguration {
    @Bean
    JwtDecoder reviewJwtDecoder(
            @Value("${platform.security.jwt-issuer-uri}") String issuer,
            @Value("${review.security.jwk-set-uri}") String jwks,
            @Value("${review.security.audience:tutornet-api}") String audience) {
        var decoder = NimbusJwtDecoder.withJwkSetUri(jwks).validateType(false).build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getExpiresAt() != null
                        && jwt.getSubject() != null
                        && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(
                List.of(new JwtIssuerValidator(issuer), audienceValidator, new JwtTypeValidator("at+jwt"))));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter reviewJwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        var scopes = new JwtGrantedAuthoritiesConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<GrantedAuthority> authorities = new ArrayList<>(scopes.convert(jwt));
            Object roles = jwt.getClaims().get("roles");
            if (roles instanceof Collection<?> values) {
                for (Object value : values)
                    if ("ADMIN".equals(value)) authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
            }
            return authorities;
        });
        return converter;
    }
}
