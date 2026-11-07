package com.tutornet.gateway;

import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

@Component
class GatewayErrors implements WebExceptionHandler, Ordered {
  public int getOrder() {
    return -2;
  }

  public Mono<Void> handle(ServerWebExchange x, Throwable error) {
    if (x.getResponse().isCommitted()) return Mono.error(error);
    if (error instanceof ResponseStatusException status)
      return Problems.send(x, status.getStatusCode().value(), "REQUEST_REJECTED");
    return Problems.send(x, 503, "UPSTREAM_UNAVAILABLE");
  }
}
