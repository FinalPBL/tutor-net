package com.tutornet.gateway;

import java.net.URI;
import java.util.*;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(value = "gateway", ignoreUnknownFields = false)
public record GatewaySettings(
    String issuer,
    String jwks,
    String jwksFile,
    String audience,
    String keySecret,
    List<String> origins,
    List<Route> routes) {
  private static final String IDENTITY_SERVICE_HOST =
      "identity-service.tutornet-staging.svc.cluster.local";
  private static final Set<String> IDENTITY_AUTH_POST_PATHS =
      Set.of(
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
          "/api/v1/auth/google");
  private static final Set<String> IDENTITY_PUBLIC_PATHS = Set.of("/.well-known/jwks.json");

  public GatewaySettings {
    origins = origins == null ? List.of() : List.copyOf(origins);
    routes = routes == null ? List.of() : List.copyOf(routes);
  }

  public record Route(
      String id,
      String path,
      List<String> methods,
      URI target,
      boolean publicRoute,
      boolean relayToken,
      String role,
      String scope,
      Boolean enabled,
      Long maxBodyBytes,
      Long responseTimeoutMs,
      Boolean noStore,
      int limit,
      long windowMs) {
    private static final long DEFAULT_MAX_BODY_BYTES = 11L * 1024 * 1024;
    private static final long DEFAULT_RESPONSE_TIMEOUT_MS = 5000;

    @org.springframework.boot.context.properties.bind.ConstructorBinding
    public Route {
      methods = methods == null ? List.of() : List.copyOf(methods);
      enabled = enabled == null || enabled;
      maxBodyBytes = maxBodyBytes == null ? DEFAULT_MAX_BODY_BYTES : maxBodyBytes;
      responseTimeoutMs =
          responseTimeoutMs == null ? DEFAULT_RESPONSE_TIMEOUT_MS : responseTimeoutMs;
      noStore = noStore != null && noStore;
    }

    public Route(
        String id,
        String path,
        List<String> methods,
        URI target,
        boolean publicRoute,
        boolean relayToken,
        String role,
        int limit,
        long windowMs) {
      this(
          id,
          path,
          methods,
          target,
          publicRoute,
          relayToken,
          role,
          null,
          null,
          null,
          null,
          null,
          limit,
          windowMs);
    }
  }

  void validate(boolean localTest) {
    var ids = new HashSet<String>();
    var mappings = new HashSet<String>();
    if (!routes.isEmpty()
        && (issuer == null
            || audience == null
            || audience.isBlank()
            || jwks == null && jwksFile == null
            || jwks != null && jwksFile != null
            || keySecret == null
            || keySecret.length() < 32))
      throw new IllegalArgumentException(
          "Enabled routes require issuer, JWKS, audience and a 32-byte minimum HMAC key");
    if (!routes.isEmpty()) {
      requireHttps(issuer, localTest);
      if (jwks != null) requireHttps(jwks, localTest);
      if (jwksFile != null && jwksFile.isBlank())
        throw new IllegalArgumentException("Pinned JWKS file must not be blank");
    }
    for (String origin : origins) {
      var u = URI.create(origin);
      requireHttps(origin, localTest);
      if (u.getRawQuery() != null
          || u.getRawFragment() != null
          || (u.getPath() != null && !u.getPath().isEmpty()))
        throw new IllegalArgumentException("CORS origins must be exact origins");
    }
    for (var r : routes) {
      if (r.id() == null
          || !r.id().matches("[a-z0-9-]{1,64}")
          || !ids.add(r.id())
          || r.path() == null
          || !r.path().matches("(?:/[A-Za-z0-9_.-]+|/\\{[A-Za-z][A-Za-z0-9]*\\})+")
          || !r.path().startsWith("/api/v1/")
              && !Set.of("/.well-known/jwks.json").contains(r.path())
              && !localTest
          || r.path().contains("**")
          || r.path().contains("..")
          || r.path().contains("?")
          || r.methods() == null
          || r.methods().isEmpty()
          || r.scope() != null
              && (!r.scope().matches("[A-Za-z][A-Za-z0-9._:-]{0,127}")
                  || r.publicRoute()
                  || !r.relayToken())
          || r.maxBodyBytes() < 1
          || r.maxBodyBytes() > 11L * 1024 * 1024
          || r.responseTimeoutMs() < 1
          || r.responseTimeoutMs() > 60000
          || r.limit() < 1
          || r.limit() > 10000
          || r.windowMs() < 100
          || r.windowMs() > 3600000
          || r.publicRoute() && (r.relayToken() || r.role() != null || r.scope() != null))
        throw new IllegalArgumentException("Invalid or duplicate route policy");
      for (String method : r.methods()) {
        if (!Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD").contains(method)
            || r.publicRoute() && !publicMethodAllowed(r.path(), method)
            || !mappings.add(method + ":" + r.path()))
          throw new IllegalArgumentException("Invalid route method or overlap");
      }
      if (r.role() != null && !r.role().matches("[A-Z][A-Z0-9_]{0,63}"))
        throw new IllegalArgumentException("Route roles must use Identity role names");
      var u = r.target();
      if (u == null
          || !Set.of("http", "https").contains(u.getScheme())
          || u.getHost() == null
          || u.getUserInfo() != null
          || u.getRawQuery() != null
          || u.getRawFragment() != null
          || u.getPath() != null && !u.getPath().isEmpty()
          || !localTest
              && (!u.getHost().matches("[a-z0-9-]+\\.tutornet-staging\\.svc\\.cluster\\.local")
                  || u.getHost().startsWith("api-gateway.")
                  || u.getPort() != 8080))
        throw new IllegalArgumentException(
            "Routes must target approved staging Service DNS on 8080");
      if (r.publicRoute()
          && (IDENTITY_PUBLIC_PATHS.contains(r.path())
              || r.methods().contains("POST") && IDENTITY_AUTH_POST_PATHS.contains(r.path()))
          && (!localTest && (!IDENTITY_SERVICE_HOST.equals(u.getHost()) || u.getPort() != 8080)))
        throw new IllegalArgumentException(
            "Public Identity routes must target Identity Service DNS");
    }
    for (int i = 0; i < routes.size(); i++) {
      for (int j = i + 1; j < routes.size(); j++) {
        var a = routes.get(i);
        var b = routes.get(j);
        if (!Collections.disjoint(a.methods(), b.methods()) && overlaps(a.path(), b.path()))
          throw new IllegalArgumentException("Overlapping route policies are forbidden");
      }
    }
  }

  private static boolean overlaps(String a, String b) {
    var left = a.split("/");
    var right = b.split("/");
    if (left.length != right.length) return false;
    for (int i = 0; i < left.length; i++) {
      if (!left[i].equals(right[i]) && !left[i].startsWith("{") && !right[i].startsWith("{"))
        return false;
    }
    return true;
  }

  private static boolean publicMethodAllowed(String path, String method) {
    if (Set.of("GET", "HEAD").contains(method)) return true;
    return "POST".equals(method) && IDENTITY_AUTH_POST_PATHS.contains(path);
  }

  private static void requireHttps(String value, boolean localTest) {
    var u = URI.create(value);
    if (u.getHost() == null
        || u.getUserInfo() != null
        || !"https".equals(u.getScheme()) && !(localTest && "http".equals(u.getScheme())))
      throw new IllegalArgumentException("TLS URL required");
  }
}
