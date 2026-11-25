package com.tutornet.gateway;

import java.nio.charset.StandardCharsets;
import org.springframework.http.*;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

final class Problems {
  static Mono<Void> send(ServerWebExchange x, int status, String code) {
    var response = x.getResponse();
    if (response.isCommitted()) return Mono.empty();
    response.setStatusCode(HttpStatusCode.valueOf(status));
    if (status == HttpStatus.UNAUTHORIZED.value())
      response.getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
    response.getHeaders().setCacheControl("no-store");
    byte[] bytes =
        ("{\"type\":\"about:blank\",\"title\":\""
                + code
                + "\",\"status\":"
                + status
                + ",\"code\":\""
                + code
                + "\"}")
            .getBytes(StandardCharsets.UTF_8);
    return response.writeWith(Mono.just(response.bufferFactory().wrap(bytes)));
  }
}
