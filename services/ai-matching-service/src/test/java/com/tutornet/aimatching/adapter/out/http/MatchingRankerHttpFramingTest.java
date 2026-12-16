package com.tutornet.aimatching.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class MatchingRankerHttpFramingTest {
    private static final String LEARNER = "00000000-0000-0000-0000-000000000002";
    private static final String REVISION = "fd1525a9fd15316a2d503bf26ab031a61d056e98";
    private static final int MAX_BODY_BYTES = 4_096;

    @Test
    void sendsRankRequestWithExactContentLengthAndNoTransferEncoding() throws IOException {
        var observed = new AtomicReference<RequestFraming>();
        var ranker = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ranker.createContext("/rank", exchange -> replyUsingRankerFramingContract(exchange, observed));
        ranker.start();
        var previousContext = SecurityContextHolder.getContext();
        try {
            var context = SecurityContextHolder.createEmptyContext();
            var jwt = Jwt.withTokenValue("framing-test-token")
                    .header("alg", "RS256")
                    .subject(LEARNER)
                    .build();
            context.setAuthentication(
                    new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_LEARNER"))));
            SecurityContextHolder.setContext(context);

            var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .build());
            factory.setReadTimeout(Duration.ofSeconds(5));
            var client = RestClient.builder().requestFactory(factory).build();
            var properties = new MatchingProperties(
                    "", "", false, "", ranker.getAddress().getPort());
            var inputs = new HttpMatchingInputs(client, properties, bearer -> Optional.empty());
            var opportunity = JsonMapper.builder().build().createObjectNode();
            opportunity.put("learnerUserId", LEARNER);
            opportunity.put("status", "OPEN");
            opportunity.put("title", "Toán lớp 10");
            opportunity.put("subjectId", "math");
            opportunity.put("gradeId", "10");
            opportunity.put("teachingMode", "ONLINE");

            var result = inputs.modelOrderForOwner(opportunity, Map.of("a", "Piano", "b", "Gia sư Toán"));

            var framing = observed.get();
            assertThat(framing).as("rank request reached the loopback listener").isNotNull();
            assertThat(framing.transferEncodings())
                    .as("wire framing %s", framing)
                    .isEmpty();
            assertThat(framing.contentLengths()).containsExactly(Integer.toString(framing.bodyBytes()));
            assertThat(result)
                    .hasValueSatisfying(order -> assertThat(order.revision()).isEqualTo(REVISION));
        } finally {
            SecurityContextHolder.setContext(previousContext);
            ranker.stop(0);
        }
    }

    private static void replyUsingRankerFramingContract(HttpExchange exchange, AtomicReference<RequestFraming> observed)
            throws IOException {
        try (exchange) {
            var headers = exchange.getRequestHeaders();
            var body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            var framing = new RequestFraming(
                    List.copyOf(headers.getOrDefault("Content-Length", List.of())),
                    List.copyOf(headers.getOrDefault("Transfer-Encoding", List.of())),
                    body.length);
            if (!observed.compareAndSet(null, framing)
                    || !"POST".equals(exchange.getRequestMethod())
                    || body.length == 0
                    || body.length > MAX_BODY_BYTES
                    || !framing.transferEncodings().isEmpty()
                    || !framing.contentLengths().equals(List.of(Integer.toString(body.length)))) {
                exchange.sendResponseHeaders(400, -1);
                return;
            }
            byte[] response =
                    ("{\"revision\":\"" + REVISION + "\",\"groups\":[[1],[0]]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
        }
    }

    private record RequestFraming(List<String> contentLengths, List<String> transferEncodings, int bodyBytes) {}
}
