package com.tutornet.gateway;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigurationTest {
  @Test
  void overlappingPublicAndProtectedRoutesAreRejected() {
    var base =
        settings(
            "http://profile-service.tutornet-staging.svc.cluster.local:8080",
            "/api/v1/profiles/{id}",
            List.of("GET"));
    var other =
        new GatewaySettings.Route(
            "private",
            "/api/v1/profiles/me",
            List.of("GET"),
            base.routes().getFirst().target(),
            false,
            false,
            null,
            30,
            60000);
    var policy =
        new GatewaySettings(
            base.issuer(),
            base.jwks(),
            base.audience(),
            base.keySecret(),
            base.origins(),
            List.of(base.routes().getFirst(), other));
    assertThrows(IllegalArgumentException.class, () -> policy.validate(false));
  }

  GatewaySettings settings(String target, String path, List<String> methods) {
    return new GatewaySettings(
        "https://issuer.invalid",
        "https://issuer.invalid/jwks",
        "api",
        "x".repeat(32),
        List.of("https://frontend.invalid"),
        List.of(
            new GatewaySettings.Route(
                "profile", path, methods, URI.create(target), false, false, null, 30, 60000)));
  }

  @Test
  void acceptsOnlyServiceDnsAndRejectsOpenProxyTargets() {
    assertDoesNotThrow(
        () ->
            settings(
                    "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                    "/api/v1/profiles/me",
                    List.of("GET"))
                .validate(false));
    for (String uri :
        List.of(
            "http://127.0.0.1:8080",
            "http://169.254.169.254:8080",
            "http://evil.test:8080",
            "http://api-gateway.tutornet-staging.svc.cluster.local:8080",
            "http://profile-service.tutornet-staging.svc.cluster.local:8080?target=evil"))
      assertThrows(
          IllegalArgumentException.class,
          () -> settings(uri, "/api/v1/profiles/me", List.of("GET")).validate(false));
  }

  @Test
  void deniesWildcardExposureAndInvalidQuotas() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            settings(
                    "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                    "/api/v1/**",
                    List.of("GET"))
                .validate(false));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            settings(
                    "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                    "/api/v1/profiles/me",
                    List.of("TRACE"))
                .validate(false));
  }
}
