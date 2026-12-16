package com.tutornet.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.yaml.snakeyaml.Yaml;
import reactor.core.publisher.Mono;

class ConfigurationTest {
  @Test
  void c01IdentityLifecycleRoutesAreDisabledAndPreservePublicContractSecurity() throws Exception {
    var packaged =
        settingsFromYaml(Files.readString(Path.of("src/main/resources/application.yaml")));
    var manifest =
        new Yaml()
            .loadAll(
                Files.readString(
                    Path.of("../../infrastructure/kubernetes/ops2/gateway/workload.yaml")));
    var configMap =
        StreamSupport.stream(manifest.spliterator(), false)
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(document -> "ConfigMap".equals(document.get("kind")))
            .findFirst()
            .orElseThrow(AssertionError::new);
    var data = (Map<?, ?>) configMap.get("data");
    var deployed = settingsFromYaml((String) data.get("application.yaml"));

    var policies =
        List.of(
            new RoutePolicy(
                "identity-verification-confirm",
                "/api/v1/auth/verification/confirm",
                List.of("POST"),
                true,
                false,
                20),
            new RoutePolicy(
                "identity-email-confirm",
                "/api/v1/auth/email-verifications/confirm",
                List.of("POST"),
                true,
                false,
                20),
            new RoutePolicy(
                "identity-logout", "/api/v1/auth/logout", List.of("POST"), true, false, 60),
            new RoutePolicy(
                "identity-refresh", "/api/v1/auth/refresh", List.of("POST"), true, false, 60),
            new RoutePolicy(
                "identity-token-refresh",
                "/api/v1/auth/token/refresh",
                List.of("POST"),
                true,
                false,
                60));

    for (var configuration : List.of(packaged, deployed)) {
      for (var policy : policies) {
        var route =
            configuration.routes().stream()
                .filter(candidate -> candidate.id().equals(policy.id()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing route " + policy.id()));
        assertEquals(policy.path(), route.path(), policy.id());
        assertEquals(policy.methods(), route.methods(), policy.id());
        assertEquals(policy.publicRoute(), route.publicRoute(), policy.id());
        assertEquals(policy.relayToken(), route.relayToken(), policy.id());
        assertFalse(route.enabled(), policy.id());
        assertEquals(policy.limit(), route.limit(), policy.id());
        assertEquals(60000, route.windowMs(), policy.id());
        assertEquals(
            "http://identity-service.tutornet-staging.svc.cluster.local:8080",
            route.target().toString(),
            policy.id());
      }
    }
  }

  @Test
  void c01P0AvatarRouteRequiresJwtWhileOtherProfileAndSkillRoutesStayDisabled()
      throws Exception {
    var packaged =
        settingsFromYaml(Files.readString(Path.of("src/main/resources/application.yaml")));
    var manifest =
        new Yaml()
            .loadAll(
                Files.readString(
                    Path.of("../../infrastructure/kubernetes/ops2/gateway/workload.yaml")));
    var configMap =
        StreamSupport.stream(manifest.spliterator(), false)
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(document -> "ConfigMap".equals(document.get("kind")))
            .findFirst()
            .orElseThrow(AssertionError::new);
    var data = (Map<?, ?>) configMap.get("data");
    var deployed = settingsFromYaml((String) data.get("application.yaml"));
    var profileTarget = "http://profile-service.tutornet-staging.svc.cluster.local:8080";
    var skillTarget = "http://skill-service.tutornet-staging.svc.cluster.local:8080";
    var policies =
        List.of(
            new P0RoutePolicy(
                "profile-me",
                "/api/v1/profiles/me",
                List.of("GET", "PATCH"),
                profileTarget,
                null,
                60),
            new P0RoutePolicy(
                "profile-avatar",
                "/api/v1/profiles/me/avatar",
                List.of("PUT", "DELETE"),
                profileTarget,
                null,
                30),
            new P0RoutePolicy(
                "profile-public-avatar",
                "/api/v1/profiles/{userId}/avatar",
                List.of("GET"),
                profileTarget,
                null,
                60),
            new P0RoutePolicy(
                "profile-tutor",
                "/api/v1/tutors/{userId}",
                List.of("GET"),
                profileTarget,
                null,
                60),
            new P0RoutePolicy(
                "profile-learner",
                "/api/v1/learners/{userId}",
                List.of("GET"),
                profileTarget,
                null,
                60),
            new P0RoutePolicy(
                "profile-locations", "/api/v1/locations", List.of("GET"), profileTarget, null, 60),
            new P0RoutePolicy(
                "profile-location",
                "/api/v1/locations/{id}",
                List.of("GET"),
                profileTarget,
                null,
                60),
            new P0RoutePolicy(
                "skill-grades-list", "/api/v1/grades", List.of("GET"), skillTarget, null, 60),
            new P0RoutePolicy(
                "skill-skills-list", "/api/v1/skills", List.of("GET"), skillTarget, null, 60),
            new P0RoutePolicy(
                "skill-relationship-list",
                "/api/v1/skills/{skillId}/relationships",
                List.of("GET"),
                skillTarget,
                null,
                60),
            new P0RoutePolicy(
                "skill-subjects-list", "/api/v1/subjects", List.of("GET"), skillTarget, null, 60),
            new P0RoutePolicy(
                "skill-tutor-teaching-pairs",
                "/api/v1/tutors/{tutorUserId}/teaching-pairs",
                List.of("PUT"),
                skillTarget,
                "TUTOR",
                30),
            new P0RoutePolicy(
                "skill-tutor-capabilities-read",
                "/api/v1/tutors/{tutorUserId}/capabilities",
                List.of("GET"),
                skillTarget,
                null,
                60),
            new P0RoutePolicy(
                "skill-tutor-capabilities-write",
                "/api/v1/tutors/{tutorUserId}/capabilities",
                List.of("PUT"),
                skillTarget,
                "TUTOR",
                30),
            new P0RoutePolicy(
                "skill-tutor-skills",
                "/api/v1/tutors/{tutorUserId}/skills",
                List.of("PUT"),
                skillTarget,
                "TUTOR",
                30),
            new P0RoutePolicy(
                "skill-tutor-capability",
                "/api/v1/tutors/{tutorUserId}/capability",
                List.of("GET"),
                skillTarget,
                null,
                60));

    for (var configuration : List.of(packaged, deployed)) {
      for (var policy : policies) {
        var route =
            configuration.routes().stream()
                .filter(candidate -> candidate.id().equals(policy.id()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing route " + policy.id()));
        assertEquals(policy.path(), route.path(), policy.id());
        assertEquals(policy.methods(), route.methods(), policy.id());
        assertEquals(policy.target(), route.target().toString(), policy.id());
        assertFalse(route.publicRoute(), policy.id());
        assertTrue(route.relayToken(), policy.id());
        assertEquals(policy.role(), route.role(), policy.id());
        var avatarEnabled = "profile-public-avatar".equals(policy.id());
        assertEquals(avatarEnabled, route.enabled(), policy.id());
        assertEquals(
            avatarEnabled,
            configuration.routes().stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.enabled()))
                .anyMatch(candidate -> candidate.id().equals(policy.id())),
            policy.id() + " registration must match its explicit enabled policy");
        assertEquals(policy.limit(), route.limit(), policy.id());
        assertEquals(60000, route.windowMs(), policy.id());
      }
    }
  }

  private static GatewaySettings settingsFromYaml(String yamlText) {
    var source = new YamlPropertiesFactoryBean();
    source.setResources(new ByteArrayResource(yamlText.getBytes(StandardCharsets.UTF_8)));
    var environment = new StandardEnvironment();
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-yaml", source.getObject()));
    ConfigurationPropertySources.attach(environment);
    return Binder.get(environment)
        .bind("gateway", GatewaySettings.class)
        .orElseThrow(AssertionError::new);
  }

  private record RoutePolicy(
      String id,
      String path,
      List<String> methods,
      boolean publicRoute,
      boolean relayToken,
      int limit) {}

  private record P0RoutePolicy(
      String id, String path, List<String> methods, String target, String role, int limit) {}

  @Test
  void corsExposesPaginationHeadersToConfiguredOriginsWithoutApplicationContext() {
    var settings =
        new GatewaySettings(
            "https://issuer.invalid",
            "https://issuer.invalid/jwks",
            null,
            "api",
            "x".repeat(32),
            List.of("https://frontend.test"),
            List.of(
                new GatewaySettings.Route(
                    "profile",
                    "/api/test",
                    List.of("GET"),
                    URI.create("http://profile-service.tutornet-staging.svc.cluster.local:8080"),
                    false,
                    false,
                    null,
                    30,
                    60000)));

    UrlBasedCorsConfigurationSource source = new GatewayConfiguration().corsSource(settings);
    CorsConfiguration cors =
        source.getCorsConfiguration(
            MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                    .header("Origin", "https://frontend.test")
                    .build()));

    assertNotNull(cors);
    assertEquals(List.of("https://frontend.test"), cors.getAllowedOrigins());
    assertTrue(cors.getExposedHeaders().containsAll(List.of("X-Page", "X-Size", "X-Has-Next")));
  }

  @Test
  void jwtAuthenticationConverterExposesExactSpaceDelimitedScopes() {
    var jwt =
        Jwt.withTokenValue("test-token")
            .header("alg", "RS256")
            .issuer("https://issuer.test")
            .subject("learner-1")
            .audience(List.of("test-api"))
            .claim("roles", List.of("LEARNER"))
            .claim("scope", "profile.read ai.assistant.recommend ai.assistant.recommendations")
            .build();

    var authentication =
        new GatewayConfiguration().jwtAuthenticationConverter().convert(jwt).block();

    assertNotNull(authentication);
    assertTrue(
        authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_LEARNER")));
    assertTrue(
        authentication.getAuthorities().stream()
            .anyMatch(
                authority -> authority.getAuthority().equals("SCOPE_ai.assistant.recommend")));
    assertTrue(
        authentication.getAuthorities().stream()
            .noneMatch(
                authority -> authority.getAuthority().equals("SCOPE_ai.assistant.recommendation")));
  }

  @Test
  void sixSchedulingAndSocialGraphReadRoutesUseApprovedProtectedPolicy() throws Exception {
    var environment = new StandardEnvironment();
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-routes", yaml.getObject()));
    ConfigurationPropertySources.attach(environment);

    var settings =
        Binder.get(environment)
            .bind("gateway", GatewaySettings.class)
            .orElseThrow(AssertionError::new);
    var expected =
        Map.of(
            "scheduling-tutor-availability",
            List.of("/api/v1/tutors/{tutorUserId}/availability", "scheduling-service"),
            "scheduling-sessions",
            List.of("/api/v1/sessions", "scheduling-service"),
            "scheduling-session-detail",
            List.of("/api/v1/sessions/{sessionId}", "scheduling-service"),
            "social-graph-followers",
            List.of("/api/v1/me/followers", "social-graph-service"),
            "social-graph-following",
            List.of("/api/v1/me/following", "social-graph-service"),
            "social-graph-connections",
            List.of("/api/v1/me/connections", "social-graph-service"));

    assertEquals(
        expected.keySet(),
        settings.routes().stream()
            .filter(route -> Boolean.TRUE.equals(route.enabled()))
            .filter(route -> !route.id().equals("profile-client-logs"))
            .filter(route -> !route.id().equals("ai-assistant-tutor-recommendations"))
            .filter(route -> !route.id().startsWith("subscription-me"))
            .map(GatewaySettings.Route::id)
            .collect(java.util.stream.Collectors.toSet()));
    for (var route :
        settings.routes().stream()
            .filter(route -> Boolean.TRUE.equals(route.enabled()))
            .filter(route -> !route.id().equals("profile-client-logs"))
            .filter(route -> !route.id().equals("ai-assistant-tutor-recommendations"))
            .filter(route -> !route.id().startsWith("subscription-me"))
            .toList()) {
      assertEquals(expected.get(route.id()).get(0), route.path());
      assertEquals(List.of("GET"), route.methods());
      assertEquals(
          "http://" + expected.get(route.id()).get(1) + ".tutornet-staging.svc.cluster.local:8080",
          route.target().toString());
      assertFalse(route.publicRoute(), route.id());
      assertTrue(route.relayToken(), route.id());
      assertNull(route.role(), route.id());
      assertEquals(60, route.limit(), route.id());
      assertEquals(60000, route.windowMs(), route.id());
    }
  }

  @Test
  void clientLogIngressHasOneProtectedProfileRouteWithBoundedRateLimit() throws Exception {
    var environment = new StandardEnvironment();
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
    var overrides = new java.util.Properties();
    overrides.setProperty("gateway.issuer", "https://issuer.test");
    overrides.setProperty("gateway.jwks", "https://issuer.test/jwks");
    overrides.setProperty("gateway.audience", "test-api");
    overrides.setProperty("gateway.key-secret", "x".repeat(32));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-routes", yaml.getObject()));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-policy-test", overrides));
    ConfigurationPropertySources.attach(environment);

    var settings =
        Binder.get(environment)
            .bind("gateway", GatewaySettings.class)
            .orElseThrow(AssertionError::new);
    var clientLogRoutes =
        settings.routes().stream()
            .filter(route -> route.path().equals("/api/v1/client-logs/batch"))
            .toList();

    assertEquals(1, clientLogRoutes.size());
    var route = clientLogRoutes.getFirst();
    assertEquals("profile-client-logs", route.id());
    assertEquals(List.of("POST"), route.methods());
    assertEquals(
        "http://profile-service.tutornet-staging.svc.cluster.local:8080",
        route.target().toString());
    assertFalse(route.publicRoute());
    assertTrue(route.relayToken());
    assertEquals(30, route.limit());
    assertEquals(60000, route.windowMs());
    assertDoesNotThrow(() -> settings.validate(false));
  }

  @Test
  void profileClientLogsCatalogBindingAndGatewayConfigStayDisabledUntilHealth() throws Exception {
    var yaml = new Yaml();
    var catalog =
        (Map<?, ?>)
            yaml.load(Files.readString(Path.of("src/test/resources/local-e2e-route-catalog.json")));
    var bindingCatalog =
        (Map<?, ?>)
            yaml.load(Files.readString(Path.of("../../scripts/local-e2e/local-binding-catalog.json")));
    var packaged =
        settingsFromYaml(Files.readString(Path.of("src/main/resources/application.yaml")));
    var manifest =
        yaml.loadAll(
            Files.readString(Path.of("../../infrastructure/kubernetes/ops2/gateway/workload.yaml")));
    var configMap =
        StreamSupport.stream(manifest.spliterator(), false)
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(document -> "ConfigMap".equals(document.get("kind")))
            .findFirst()
            .orElseThrow(AssertionError::new);
    var data = (Map<?, ?>) configMap.get("data");
    var deployed = settingsFromYaml((String) data.get("application.yaml"));

    for (var settings : List.of(packaged, deployed)) {
      var gatewayRoutes =
          settings.routes().stream()
              .filter(route -> "/api/v1/client-logs/batch".equals(route.path()))
              .toList();
      assertEquals(1, gatewayRoutes.size());
      var gatewayRoute = gatewayRoutes.getFirst();
      assertEquals(List.of("POST"), gatewayRoute.methods());
      assertFalse(gatewayRoute.publicRoute());
      assertTrue(gatewayRoute.relayToken());
      assertFalse(gatewayRoute.enabled(), gatewayRoute.id());
      assertEquals(30, gatewayRoute.limit());
      assertEquals(60000, gatewayRoute.windowMs());
    }

    var plannedClientLogRoutes =
        ((List<?>) catalog.get("plannedRoutes")).stream()
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(route -> "/api/v1/client-logs/batch".equals(route.get("path")))
            .toList();
    assertEquals(1, plannedClientLogRoutes.size());
    var plannedRoute = plannedClientLogRoutes.getFirst();
    assertEquals("profile", plannedRoute.get("service"));
    assertEquals(List.of("POST"), plannedRoute.get("methods"));
    assertEquals("validated-bearer", plannedRoute.get("auth"));
    assertEquals(Boolean.TRUE, plannedRoute.get("relayToken"));
    assertEquals("disabled-until-health", plannedRoute.get("state"));

    var clientLogRoutes =
        ((List<?>) catalog.get("routes")).stream()
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(route -> "/api/v1/client-logs/batch".equals(route.get("path")))
            .toList();
    assertEquals(1, clientLogRoutes.size());
    var route = clientLogRoutes.getFirst();
    assertEquals("profile-client-logs", route.get("id"));
    assertEquals(List.of("POST"), route.get("methods"));
    assertEquals(Boolean.FALSE, route.get("publicRoute"));
    assertEquals(Boolean.TRUE, route.get("relayToken"));
    assertEquals(Boolean.FALSE, route.get("enabled"));
    assertEquals("disabled-until-health", route.get("state"));

    var profileBindings =
        ((List<?>) bindingCatalog.get("bindings")).stream()
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(binding -> "profile".equals(binding.get("service")))
            .toList();
    assertEquals(1, profileBindings.size());
    var profileBinding = profileBindings.getFirst();
    assertEquals(
        "http://" + profileBinding.get("host") + ":" + profileBinding.get("port"),
        route.get("target"));
  }

  @Test
  void subscriptionRoutesAreProtectedRelayedDisabledAndUseApprovedLimits() throws Exception {
    var environment = new StandardEnvironment();
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-routes", yaml.getObject()));
    ConfigurationPropertySources.attach(environment);

    var settings =
        Binder.get(environment)
            .bind("gateway", GatewaySettings.class)
            .orElseThrow(AssertionError::new);
    var routes =
        settings.routes().stream()
            .filter(route -> route.path().startsWith("/api/v1/subscriptions/me"))
            .toList();

    assertEquals(2, routes.size());
    var byId =
        routes.stream()
            .collect(java.util.stream.Collectors.toMap(GatewaySettings.Route::id, route -> route));
    var read = byId.get("subscription-me");
    assertNotNull(read);
    assertEquals("/api/v1/subscriptions/me", read.path());
    assertEquals(List.of("GET"), read.methods());
    assertEquals(
        "http://subscription-service.tutornet-staging.svc.cluster.local:8080",
        read.target().toString());
    assertFalse(read.publicRoute());
    assertTrue(read.relayToken());
    assertFalse(read.enabled());
    assertEquals(60, read.limit());
    assertEquals(60000, read.windowMs());
    assertEquals(5000, read.responseTimeoutMs());

    var update = byId.get("subscription-me-plan");
    assertNotNull(update);
    assertEquals("/api/v1/subscriptions/me/plan", update.path());
    assertEquals(List.of("PUT"), update.methods());
    assertEquals(read.target(), update.target());
    assertFalse(update.publicRoute());
    assertTrue(update.relayToken());
    assertFalse(update.enabled());
    assertEquals(30, update.limit());
    assertEquals(60000, update.windowMs());
    assertEquals(5000, update.responseTimeoutMs());
  }

  @Test
  void preparedConfigMapKeepsSubscriptionRoutesDisabled() throws Exception {
    var manifest =
        new Yaml()
            .loadAll(
                Files.readString(
                    Path.of("../../infrastructure/kubernetes/ops2/gateway/workload.yaml")));
    var configMap =
        StreamSupport.stream(manifest.spliterator(), false)
            .filter(Map.class::isInstance)
            .map(Map.class::cast)
            .filter(document -> "ConfigMap".equals(document.get("kind")))
            .findFirst()
            .orElseThrow(AssertionError::new);
    var data = (Map<?, ?>) configMap.get("data");
    var applicationYaml = (String) data.get("application.yaml");
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ByteArrayResource(applicationYaml.getBytes(StandardCharsets.UTF_8)));
    var environment = new StandardEnvironment();
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-config-map", yaml.getObject()));
    ConfigurationPropertySources.attach(environment);

    var settings =
        Binder.get(environment)
            .bind("gateway", GatewaySettings.class)
            .orElseThrow(AssertionError::new);
    var routes =
        settings.routes().stream()
            .filter(route -> Set.of("subscription-me", "subscription-me-plan").contains(route.id()))
            .toList();

    assertEquals(2, routes.size());
    assertTrue(routes.stream().noneMatch(GatewaySettings.Route::enabled));
    assertTrue(routes.stream().allMatch(GatewaySettings.Route::relayToken));
    assertTrue(routes.stream().noneMatch(GatewaySettings.Route::publicRoute));
  }

  @Test
  void aiAssistantRouteRequiresLearnerScopeAndRemainsDisabled() throws Exception {
    var environment = new StandardEnvironment();
    var yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new FileSystemResource("src/main/resources/application.yaml"));
    var overrides = new java.util.Properties();
    overrides.setProperty("gateway.issuer", "https://issuer.test");
    overrides.setProperty("gateway.jwks", "https://issuer.test/jwks");
    overrides.setProperty("gateway.audience", "test-api");
    overrides.setProperty("gateway.key-secret", "x".repeat(32));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-routes", yaml.getObject()));
    environment
        .getPropertySources()
        .addFirst(new PropertiesPropertySource("gateway-policy-test", overrides));
    ConfigurationPropertySources.attach(environment);

    var settings =
        Binder.get(environment)
            .bind("gateway", GatewaySettings.class)
            .orElseThrow(AssertionError::new);
    var aiRoutes =
        settings.routes().stream()
            .filter(route -> route.path().equals("/api/v1/ai/assistant/tutor-recommendations"))
            .toList();

    assertEquals(1, aiRoutes.size());
    var route = aiRoutes.getFirst();
    assertEquals("ai-assistant-tutor-recommendations", route.id());
    assertEquals(List.of("POST"), route.methods());
    assertEquals(
        "http://ai-matching-service.tutornet-staging.svc.cluster.local:8080",
        route.target().toString());
    assertEquals("LEARNER", route.role());
    assertEquals("ai.assistant.recommend", route.scope());
    assertTrue(route.relayToken());
    assertFalse(route.publicRoute());
    assertFalse(route.enabled());
    assertEquals(8192, route.maxBodyBytes());
    assertEquals(30000, route.responseTimeoutMs());
    assertTrue(route.noStore());
    assertDoesNotThrow(() -> settings.validate(false));

    var jwt =
        Jwt.withTokenValue("test-token")
            .header("alg", "RS256")
            .issuer("https://issuer.test")
            .subject("learner-1")
            .audience(List.of("test-api"))
            .build();
    var learnerWithScope =
        new JwtAuthenticationToken(
            jwt,
            List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "ROLE_LEARNER"),
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "SCOPE_ai.assistant.recommend")));
    var learnerWithoutScope =
        new JwtAuthenticationToken(
            jwt,
            List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "ROLE_LEARNER")));
    var learnerWithOtherScope =
        new JwtAuthenticationToken(
            jwt,
            List.of(
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "ROLE_LEARNER"),
                new org.springframework.security.core.authority.SimpleGrantedAuthority(
                    "SCOPE_ai.assistant.recommendations")));

    assertTrue(GatewayConfiguration.isAuthorized(learnerWithScope, route));
    assertFalse(GatewayConfiguration.isAuthorized(learnerWithoutScope, route));
    assertFalse(GatewayConfiguration.isAuthorized(learnerWithOtherScope, route));
  }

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
            null,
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
        null,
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

  @Test
  void permitsOnlyIdentityAuthenticationPostRoutesToBePublic() {
    for (String path :
        List.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/token/refresh",
            "/api/v1/auth/logout",
            "/api/v1/auth/verification/request",
            "/api/v1/auth/email-verifications/resend",
            "/api/v1/auth/verification/confirm",
            "/api/v1/auth/email-verifications/confirm",
            "/api/v1/auth/password/reset/request",
            "/api/v1/auth/password-reset-requests",
            "/api/v1/auth/password/reset/confirm",
            "/api/v1/auth/password-resets/confirm",
            "/api/v1/auth/google")) {
      assertDoesNotThrow(
          () ->
              withPolicy(
                      settings(
                          "http://identity-service.tutornet-staging.svc.cluster.local:8080",
                          path,
                          List.of("POST")),
                      true,
                      null)
                  .validate(false));
    }

    for (String target :
        List.of(
            "http://profile-service.tutornet-staging.svc.cluster.local:8080",
            "http://marketplace-service.tutornet-staging.svc.cluster.local:8080",
            "http://other-service.tutornet-staging.svc.cluster.local:8080")) {
      assertThrows(
          IllegalArgumentException.class,
          () ->
              withPolicy(settings(target, "/api/v1/auth/login", List.of("POST")), true, null)
                  .validate(false));
    }

    for (String path : List.of("/api/v1/auth/me", "/api/v1/users/me")) {
      assertThrows(
          IllegalArgumentException.class,
          () ->
              withPolicy(
                      settings(
                          "http://identity-service.tutornet-staging.svc.cluster.local:8080",
                          path,
                          List.of("POST")),
                      true,
                      null)
                  .validate(false));
    }
  }

  @Test
  void publicJwksRouteMustTargetIdentityService() {
    assertThrows(
        IllegalArgumentException.class,
        () ->
            withPolicy(
                    settings(
                        "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                        "/.well-known/jwks.json",
                        List.of("GET")),
                    true,
                    null)
                .validate(false));
  }

  @Test
  void requiresIdentityRoleClaimsToBeConfiguredAsRoles() {
    var route =
        settings(
            "http://profile-service.tutornet-staging.svc.cluster.local:8080",
            "/api/v1/profiles/me",
            List.of("GET"));
    assertDoesNotThrow(() -> withPolicy(route, false, "TUTOR").validate(false));
    assertThrows(
        IllegalArgumentException.class,
        () -> withPolicy(route, false, "SCOPE_profile").validate(false));
  }

  @Test
  void staleScopeConfigurationCannotBeSilentlyIgnored() {
    var properties = GatewaySettings.class.getAnnotation(ConfigurationProperties.class);
    assertNotNull(properties);
    assertFalse(properties.ignoreUnknownFields());
  }

  @Test
  void acceptsExactlyOneTrustedJwksSource() throws Exception {
    var key = new RSAKeyGenerator(2048).keyID("pinned-test").generate();
    var file = Files.createTempFile("gateway-jwks", ".json");
    Files.writeString(file, new JWKSet(key.toPublicJWK()).toString());
    var route =
        new GatewaySettings.Route(
            "profile",
            "/api/v1/profiles/me",
            List.of("GET"),
            URI.create("https://profile-service.tutornet-staging.svc.cluster.local:8080"),
            false,
            false,
            null,
            30,
            60000);
    var pinned =
        new GatewaySettings(
            "https://issuer.invalid",
            null,
            file.toString(),
            "api",
            "x".repeat(32),
            List.of("https://frontend.invalid"),
            List.of(route));
    assertDoesNotThrow(() -> pinned.validate(false));
    assertNotNull(new GatewayConfiguration().decoder(pinned));
    Files.writeString(file, "{\"keys\":[]}");
    assertThrows(IllegalArgumentException.class, () -> new GatewayConfiguration().decoder(pinned));
    var both =
        new GatewaySettings(
            "https://issuer.invalid",
            "https://issuer.invalid/jwks",
            file.toString(),
            "api",
            "x".repeat(32),
            List.of("https://frontend.invalid"),
            List.of(route));
    assertThrows(IllegalArgumentException.class, () -> both.validate(false));
    Files.deleteIfExists(file);
  }

  @Test
  void rejectsUnknownRoutePropertyDuringRealConfigurationBinding() {
    new ApplicationContextRunner()
        .withUserConfiguration(BindingConfiguration.class)
        .withPropertyValues(
            "gateway.routes[0].id=profile",
            "gateway.routes[0].path=/api/v1/profiles/me",
            "gateway.routes[0].methods[0]=GET",
            "gateway.routes[0].target=https://profile-service.tutornet-staging.svc.cluster.local:8080",
            "gateway.routes[0].limit=30",
            "gateway.routes[0].window-ms=60000",
            "gateway.routes[0].scope-prototype=profile.read")
        .run(
            context -> {
              assertInstanceOf(
                  ConfigurationPropertiesBindException.class, context.getStartupFailure());
            });
  }

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(GatewaySettings.class)
  static class BindingConfiguration {}

  @Test
  void acceptsTokenAtTheCurrentTimeWithZeroClockSkew() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    var jwt = timestampJwt(now, 0, 0, 1);

    assertFalse(
        GatewayConfiguration.jwtValidator(
                settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
            .validate(jwt)
            .hasErrors());
  }

  @Test
  void rejectsFutureIssuedAtOneSecondBeyondTheClock() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    var jwt = timestampJwt(now, 1, 0, 80);

    assertTrue(
        GatewayConfiguration.jwtValidator(
                settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
            .validate(jwt)
            .hasErrors());
  }

  @Test
  void rejectsExpiredTokensOneSecondBeforeTheClock() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    var jwt = timestampJwt(now, -100, -100, -1);

    assertTrue(
        GatewayConfiguration.jwtValidator(
                settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
            .validate(jwt)
            .hasErrors());
  }

  @Test
  void rejectsFutureNotBeforeOneSecondBeyondTheClock() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    var jwt = timestampJwt(now, 0, 1, 1);

    assertTrue(
        GatewayConfiguration.jwtValidator(
                settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
            .validate(jwt)
            .hasErrors());
  }

  @Test
  void rejectsThePreviouslyAcceptedThirtySecondTimestampAllowance() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    var jwt = timestampJwt(now, 30, 0, 80);

    assertTrue(
        GatewayConfiguration.jwtValidator(
                settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
            .validate(jwt)
            .hasErrors());
  }

  @Test
  void rejectsTokensMissingMandatoryTimestampClaims() {
    var now = Instant.parse("2026-11-09T00:00:00Z");
    for (String missing : List.of("iat", "nbf", "exp")) {
      var builder =
          Jwt.withTokenValue("test-token")
              .headers(headers -> headers.put("typ", "at+jwt"))
              .claim("iss", "https://issuer.invalid")
              .claim("aud", List.of("api"))
              .claim("sub", "123e4567-e89b-12d3-a456-426614174000")
              .claim("sid", "123e4567-e89b-12d3-a456-426614174001")
              .claim("auth_version", 1)
              .claim("roles", List.of("TUTOR"));
      if (!missing.equals("iat")) builder.claim("iat", now);
      if (!missing.equals("nbf")) builder.claim("nbf", now);
      if (!missing.equals("exp")) builder.claim("exp", now.plusSeconds(1));

      assertTrue(
          GatewayConfiguration.jwtValidator(
                  settings("https://issuer.invalid/jwks"), Clock.fixed(now, ZoneOffset.UTC))
              .validate(builder.build())
              .hasErrors(),
          missing);
    }
  }

  private Jwt timestampJwt(Instant now, long iatOffset, long nbfOffset, long expOffset) {
    return Jwt.withTokenValue("test-token")
        .headers(headers -> headers.put("typ", "at+jwt"))
        .claim("iss", "https://issuer.invalid")
        .claim("aud", List.of("api"))
        .claim("sub", "123e4567-e89b-12d3-a456-426614174000")
        .claim("sid", "123e4567-e89b-12d3-a456-426614174001")
        .claim("auth_version", 1)
        .claim("roles", List.of("TUTOR"))
        .claim("iat", now.plusSeconds(iatOffset))
        .claim("nbf", now.plusSeconds(nbfOffset))
        .claim("exp", now.plusSeconds(expOffset))
        .build();
  }

  private GatewaySettings settings(String jwks) {
    return new GatewaySettings(
        "https://issuer.invalid",
        jwks,
        null,
        "api",
        "x".repeat(32),
        List.of("https://frontend.invalid"),
        List.of());
  }

  @Test
  void relayMissingPrincipalFailsClosedWithoutInvokingDownstream() {
    var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/relay").build());
    var invoked = new AtomicReference<Boolean>(false);
    var route =
        settings(
                "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                "/api/v1/profiles/me",
                List.of("GET"))
            .routes()
            .getFirst();
    var relayRoute =
        new GatewaySettings.Route(
            route.id(),
            route.path(),
            route.methods(),
            route.target(),
            false,
            true,
            null,
            route.limit(),
            route.windowMs());

    GatewayConfiguration.relayOrStrip(
            exchange,
            ignored -> {
              invoked.set(true);
              return Mono.empty();
            },
            relayRoute)
        .block();

    assertFalse(invoked.get());
    assertEquals(401, exchange.getResponse().getStatusCode().value());
    assertEquals(
        "application/problem+json",
        exchange.getResponse().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
  }

  @Test
  void relaySuccessfulDownstreamCompletionDoesNotTriggerUnauthorizedFallback() {
    var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/relay").build());
    var jwt = Jwt.withTokenValue("safe-token").header("alg", "RS256").claim("sub", "user").build();
    var principal = new JwtAuthenticationToken(jwt);
    var invoked = new AtomicReference<Boolean>(false);
    var authenticated = exchange.mutate().principal(Mono.just(principal)).build();
    var route =
        settings(
                "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                "/api/v1/profiles/me",
                List.of("GET"))
            .routes()
            .getFirst();
    var relayRoute =
        new GatewaySettings.Route(
            route.id(),
            route.path(),
            route.methods(),
            route.target(),
            false,
            true,
            null,
            route.limit(),
            route.windowMs());

    GatewayConfiguration.relayOrStrip(
            authenticated,
            ignored -> {
              invoked.set(true);
              return Mono.empty();
            },
            relayRoute)
        .block();

    assertTrue(invoked.get());
    assertNull(authenticated.getResponse().getStatusCode());
    assertNull(authenticated.getResponse().getHeaders().getFirst(HttpHeaders.CONTENT_TYPE));
  }

  @Test
  void relayDownstreamErrorIsNotConvertedToMissingAuthentication() {
    var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/relay").build());
    var jwt = Jwt.withTokenValue("safe-token").header("alg", "RS256").claim("sub", "user").build();
    var principal = new JwtAuthenticationToken(jwt);
    var authenticated = exchange.mutate().principal(Mono.just(principal)).build();
    var route =
        settings(
                "http://profile-service.tutornet-staging.svc.cluster.local:8080",
                "/api/v1/profiles/me",
                List.of("GET"))
            .routes()
            .getFirst();
    var relayRoute =
        new GatewaySettings.Route(
            route.id(),
            route.path(),
            route.methods(),
            route.target(),
            false,
            true,
            null,
            route.limit(),
            route.windowMs());

    var error =
        assertThrows(
            IllegalStateException.class,
            () ->
                GatewayConfiguration.relayOrStrip(
                        authenticated,
                        ignored -> Mono.error(new IllegalStateException("downstream")),
                        relayRoute)
                    .block());

    assertEquals("downstream", error.getMessage());
    assertNull(authenticated.getResponse().getStatusCode());
  }

  private GatewaySettings withPolicy(GatewaySettings settings, boolean publicRoute, String role) {
    var route = settings.routes().getFirst();
    return new GatewaySettings(
        settings.issuer(),
        settings.jwks(),
        settings.jwksFile(),
        settings.audience(),
        settings.keySecret(),
        settings.origins(),
        List.of(
            new GatewaySettings.Route(
                route.id(),
                route.path(),
                route.methods(),
                route.target(),
                publicRoute,
                false,
                role,
                route.limit(),
                route.windowMs())));
  }
}
