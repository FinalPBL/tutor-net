import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.time.Instant;
import java.util.*;

/** JDK-only local fixture generator. Never included in the application jar. */
public class LocalFixtures {
  static final String ISSUER = "http://localhost:58083";
  static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

  static String b64(byte[] bytes) {
    return B64.encodeToString(bytes);
  }

  static byte[] unsigned(java.math.BigInteger value) {
    byte[] b = value.toByteArray();
    return b.length > 1 && b[0] == 0 ? Arrays.copyOfRange(b, 1, b.length) : b;
  }

  static String json(Object value) {
    if (value == null) return "null";
    if (value instanceof String s)
      return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    if (value instanceof Map<?, ?> m)
      return "{"
          + String.join(
              ",",
              m.entrySet().stream()
                  .map(e -> json(e.getKey().toString()) + ":" + json(e.getValue()))
                  .toList())
          + "}";
    if (value instanceof Collection<?> c)
      return "[" + String.join(",", c.stream().map(LocalFixtures::json).toList()) + "]";
    return value.toString();
  }

  static void write(Path path, Object object) throws Exception {
    Files.createDirectories(path.getParent());
    Files.writeString(path, json(object), StandardCharsets.UTF_8);
  }

  static String jwt(PrivateKey key, String user, String audience, String issuer, long expires)
      throws Exception {
    String h =
        b64(
            json(Map.of("alg", "RS256", "kid", "profile-local-key", "typ", "JWT"))
                .getBytes(StandardCharsets.UTF_8));
    String p =
        b64(
            json(Map.of(
                    "sub",
                    user,
                    "iss",
                    issuer,
                    "aud",
                    List.of(audience),
                    "iat",
                    Instant.now().minusSeconds(7200).getEpochSecond(),
                    "exp",
                    expires))
                .getBytes(StandardCharsets.UTF_8));
    Signature sig = Signature.getInstance("SHA256withRSA");
    sig.initSign(key);
    sig.update((h + "." + p).getBytes(StandardCharsets.US_ASCII));
    return h + "." + p + "." + b64(sig.sign());
  }

  public static void main(String[] args) throws Exception {
    Path root = Path.of(args.length == 0 ? "." : args[0]).toAbsolutePath().normalize();
    if (!Files.exists(root.resolve("pom.xml")))
      throw new IllegalArgumentException("Run in profile-service or pass its path");
    Path local = root.resolve(".local"), mappings = local.resolve("wiremock/mappings");
    Files.createDirectories(mappings);
    Path keyFile = local.resolve("private-key.pk8");
    PrivateKey key;
    if (Files.exists(keyFile))
      key =
          KeyFactory.getInstance("RSA")
              .generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(keyFile)));
    else {
      KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
      gen.initialize(2048);
      key = gen.generateKeyPair().getPrivate();
      Files.write(keyFile, key.getEncoded());
    }
    RSAPrivateCrtKey rsa = (RSAPrivateCrtKey) key;
    Object jwks =
        Map.of(
            "keys",
            List.of(
                Map.of(
                    "kty",
                    "RSA",
                    "kid",
                    "profile-local-key",
                    "use",
                    "sig",
                    "alg",
                    "RS256",
                    "n",
                    b64(unsigned(rsa.getModulus())),
                    "e",
                    b64(unsigned(rsa.getPublicExponent())))));
    write(
        mappings.resolve("jwks.json"),
        Map.of(
            "request",
            Map.of("method", "GET", "url", "/.well-known/jwks.json"),
            "response",
            Map.of(
                "status",
                200,
                "headers",
                Map.of("Content-Type", "application/json"),
                "jsonBody",
                jwks)));
    String basic =
        Base64.getEncoder()
            .encodeToString("profile-local:local-only-secret".getBytes(StandardCharsets.UTF_8));
    write(
        mappings.resolve("token.json"),
        Map.of(
            "request",
            Map.of(
                "method",
                "POST",
                "url",
                "/oauth2/token",
                "headers",
                Map.of("Authorization", Map.of("equalTo", "Basic " + basic)),
                "bodyPatterns",
                List.of(Map.of("contains", "grant_type=client_credentials"))),
            "response",
            Map.of(
                "status",
                200,
                "headers",
                Map.of("Content-Type", "application/json"),
                "jsonBody",
                Map.of(
                    "access_token",
                    "local-service-token",
                    "token_type",
                    "Bearer",
                    "expires_in",
                    300))));
    var tokens = new LinkedHashMap<String, Object>();
    var ids = new LinkedHashMap<String, Object>();
    var events = new ArrayList<String>();
    String[] names = {
      "learner", "tutor", "dual", "disabled", "pending", "timeout", "noRole", "admin"
    };
    for (int i = 0; i < names.length; i++) {
      String name = names[i], id = String.format("00000000-0000-4000-8000-%012d", i + 1);
      ids.put(name + "UserId", id);
      List<String> roles =
          switch (name) {
            case "admin" -> List.of("ADMIN");
            case "learner", "pending" -> List.of("LEARNER");
            case "dual" -> List.of("LEARNER", "TUTOR");
            case "noRole" -> List.of();
            default -> List.of("TUTOR");
          };
      var response = new LinkedHashMap<String, Object>();
      response.put("status", 200);
      response.put("headers", Map.of("Content-Type", "application/json"));
      response.put(
          "jsonBody",
          Map.of(
              "userId",
              id,
              "roles",
              roles,
              "accountEnabled",
              !name.equals("disabled"),
              "version",
              1));
      if (name.equals("timeout")) response.put("fixedDelayMilliseconds", 3000);
      write(
          mappings.resolve(name + ".json"),
          Map.of(
              "request",
              Map.of(
                  "method",
                  "GET",
                  "url",
                  "/internal/v1/users/" + id + "/access-context",
                  "headers",
                  Map.of("Authorization", Map.of("equalTo", "Bearer local-service-token"))),
              "response",
              response));
      tokens.put(
          name + "Token",
          jwt(
              key,
              id,
              "profile-service",
              ISSUER,
              Instant.now().plusSeconds(3600).getEpochSecond()));
      if (!Set.of("pending", "timeout", "disabled", "noRole").contains(name)) {
        var event =
            Map.of(
                "eventId",
                String.format("10000000-0000-4000-8000-%012d", i + 1),
                "eventType",
                "identity.user.provisioned",
                "eventVersion",
                1,
                "producer",
                "identity-local",
                "occurredAt",
                "2026-09-06T12:00:00Z",
                "payload",
                Map.of("userId", id, "fullName", "Fixture " + name));
        events.add(id + "|" + json(event));
      }
    }
    String tutor = (String) ids.get("tutorUserId");
    tokens.put(
        "expiredToken",
        jwt(
            key,
            tutor,
            "profile-service",
            ISSUER,
            Instant.now().minusSeconds(3600).getEpochSecond()));
    tokens.put(
        "wrongAudienceToken",
        jwt(
            key,
            tutor,
            "wrong-audience",
            ISSUER,
            Instant.now().plusSeconds(3600).getEpochSecond()));
    tokens.put(
        "wrongIssuerToken",
        jwt(
            key,
            tutor,
            "profile-service",
            "http://wrong-issuer",
            Instant.now().plusSeconds(3600).getEpochSecond()));
    KeyPairGenerator other = KeyPairGenerator.getInstance("RSA");
    other.initialize(2048);
    tokens.put(
        "badSignatureToken",
        jwt(
            other.generateKeyPair().getPrivate(),
            tutor,
            "profile-service",
            ISSUER,
            Instant.now().plusSeconds(3600).getEpochSecond()));
    String serviceHeader =
        b64(
            json(Map.of("alg", "RS256", "kid", "profile-local-key", "typ", "JWT"))
                .getBytes(StandardCharsets.UTF_8));
    String servicePayload =
        b64(
            json(Map.of(
                    "sub",
                    "00000000-0000-4000-8000-000000000090",
                    "iss",
                    ISSUER,
                    "aud",
                    List.of("profile-service"),
                    "iat",
                    Instant.now().getEpochSecond(),
                    "exp",
                    Instant.now().plusSeconds(3600).getEpochSecond(),
                    "client_id",
                    "search-local",
                    "scope",
                    "profile.projection.read"))
                .getBytes(StandardCharsets.UTF_8));
    Signature serviceSignature = Signature.getInstance("SHA256withRSA");
    serviceSignature.initSign(key);
    serviceSignature.update(
        (serviceHeader + "." + servicePayload).getBytes(StandardCharsets.US_ASCII));
    tokens.put(
        "serviceToken", serviceHeader + "." + servicePayload + "." + b64(serviceSignature.sign()));
    var sample = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
    javax.imageio.ImageIO.write(sample, "png", local.resolve("sample.png").toFile());
    write(local.resolve("tokens.json"), tokens);
    write(local.resolve("users.json"), ids);
    Files.write(local.resolve("events.txt"), events, StandardCharsets.UTF_8);
    var values = new ArrayList<Object>();
    values.add(Map.of("key", "baseUrl", "value", "http://localhost:8083", "enabled", true));
    values.add(
        Map.of(
            "key", "locationId", "value", "44444444-4444-4444-8444-444444444444", "enabled", true));
    ids.forEach((k, v) -> values.add(Map.of("key", k, "value", v, "enabled", true)));
    tokens.forEach(
        (k, v) -> values.add(Map.of("key", k, "value", v, "enabled", true, "type", "secret")));
    write(
        local.resolve("postman.local.private.json"),
        Map.of(
            "name",
            "TutorNet local PRIVATE - do not share",
            "values",
            values,
            "_postman_variable_scope",
            "environment"));
    System.out.println(
        "Local fixture files prepared in .local; tokens expire in 1 hour. No secret printed.");
  }
}
