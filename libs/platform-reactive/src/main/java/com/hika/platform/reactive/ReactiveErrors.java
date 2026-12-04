package com.hika.platform.reactive;

import com.hika.platform.core.CorrelationIds;
import com.hika.platform.core.ErrorResponse;
import com.hika.platform.core.HttpErrors;
import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

public final class ReactiveErrors {
  private final JsonMapper mapper;

  public ReactiveErrors(JsonMapper mapper) {
    this.mapper = mapper;
  }

  public String correlation(ServerWebExchange exchange) {
    Object value = exchange.getAttribute(CorrelationIds.ATTRIBUTE);
    if (value instanceof String text && CorrelationIds.isValid(text)) {
      return text;
    }
    String id = CorrelationIds.resolve(List.of());
    exchange.getAttributes().put(CorrelationIds.ATTRIBUTE, id);
    return id;
  }

  public Mono<Void> write(ServerWebExchange exchange, int status) {
    return write(exchange, status, HttpErrors.response(status, correlation(exchange)));
  }

  public Mono<Void> write(ServerWebExchange exchange, int status, ErrorResponse body) {
    if (exchange.getResponse().isCommitted()) {
      return Mono.empty();
    }
    exchange.getResponse().setStatusCode(HttpStatusCode.valueOf(status));
    exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
    exchange.getResponse().getHeaders().set(CorrelationIds.HEADER, body.correlationId());
    byte[] json = mapper.writeValueAsBytes(body);
    return exchange
        .getResponse()
        .writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(json)));
  }
}
