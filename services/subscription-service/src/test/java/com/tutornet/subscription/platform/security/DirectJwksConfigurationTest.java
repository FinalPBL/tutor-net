package com.tutornet.subscription.platform.security;

import static org.assertj.core.api.Assertions.assertThatCode;

import com.tutornet.subscription.platform.configuration.SecurityProperties;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class DirectJwksConfigurationTest {
    @Test
    void createsDecoderWithoutIssuerDiscoveryWhenJwksIsConfigured() {
        var source = new MapConfigurationPropertySource(Map.of(
                "platform.security.mode", "JWT",
                "platform.security.jwt-issuer-uri", "http://127.0.0.1:1",
                "platform.security.jwt-jwk-set-uri", "http://127.0.0.1:1/.well-known/jwks.json",
                "platform.security.jwt-audience", "tutornet-api"));
        SecurityProperties properties = new Binder(source)
                .bind("platform.security", Bindable.of(SecurityProperties.class))
                .get();
        assertThatCode(() -> new SecurityConfiguration().jwtDecoder(properties)).doesNotThrowAnyException();
    }
}
