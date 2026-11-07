package com.tutornet.gateway;

import java.net.URI;
import java.util.*;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("gateway")
public record GatewaySettings(
    String issuer,
    String jwks,
    String audience,
    String keySecret,
    List<String> origins,
    List<Route> routes) {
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
      String scope,
      int limit,
      long windowMs) {}

  void validate(boolean localTest) {
    var ids = new HashSet<String>();
    var mappings = new HashSet<String>();
    if (!routes.isEmpty()
        && (issuer == null
            || audience == null
            || audience.isBlank()
            || jwks == null
            || keySecret == null
            || keySecret.length() < 32))
      throw new IllegalArgumentException(
          "Enabled routes require issuer, JWKS, audience and a 32-byte minimum HMAC key");
    if (!routes.isEmpty()) {
      requireHttps(issuer, localTest);
      requireHttps(jwks, localTest);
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
          || !r.path().startsWith("/api/v1/") && !localTest
          || r.path().contains("**")
          || r.path().contains("..")
          || r.path().contains("?")
          || r.methods() == null
          || r.methods().isEmpty()
          || r.limit() < 1
          || r.limit() > 10000
          || r.windowMs() < 100
          || r.windowMs() > 3600000
          || r.publicRoute() && (r.relayToken() || r.scope() != null))
        throw new IllegalArgumentException("Invalid or duplicate route policy");
      for (String method : r.methods()) {
        if (!Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD").contains(method)
            || r.publicRoute() && !Set.of("GET", "HEAD").contains(method)
            || !mappings.add(method + ":" + r.path()))
          throw new IllegalArgumentException("Invalid route method or overlap");
      }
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

  private static void requireHttps(String value, boolean localTest) {
    var u = URI.create(value);
    if (u.getHost() == null
        || u.getUserInfo() != null
        || !"https".equals(u.getScheme()) && !(localTest && "http".equals(u.getScheme())))
      throw new IllegalArgumentException("TLS URL required");
  }
}
