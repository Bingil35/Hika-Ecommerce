package com.hika.gateway.configuration;

import com.hika.platform.core.CorrelationIds;
import com.hika.platform.core.ErrorResponse;
import com.hika.platform.core.HttpErrors;
import java.util.List;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

@Component
public final class UpstreamErrorFilter implements GlobalFilter, Ordered {
  private final JsonMapper mapper;

  public UpstreamErrorFilter(JsonMapper mapper) {
    this.mapper = mapper;
  }

  @Override
  public int getOrder() {
    return -2;
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    var decorated =
        new ServerHttpResponseDecorator(exchange.getResponse()) {
          @Override
          public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
            var status = getStatusCode();
            if (status == null || status.value() < 400) {
              return super.writeWith(body);
            }
            String id = exchange.getAttribute(CorrelationIds.ATTRIBUTE);
            if (!CorrelationIds.isValid(id)) {
              id = CorrelationIds.resolve(List.of());
            }
            final String correlation = id;
            return DataBufferUtils.join(body, 16384)
                .map(buffer -> {
                  try {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    return sanitized(bytes, status.value(), correlation);
                  } finally {
                    DataBufferUtils.release(buffer);
                  }
                })
                .onErrorReturn(HttpErrors.response(status.value(), correlation))
                .defaultIfEmpty(HttpErrors.response(status.value(), correlation))
                .flatMap(error -> {
                  byte[] bytes = mapper.writeValueAsBytes(error);
                  getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
                  getHeaders().remove(HttpHeaders.CONTENT_ENCODING);
                  getHeaders().remove(HttpHeaders.ETAG);
                  getHeaders().setContentType(MediaType.APPLICATION_JSON);
                  getHeaders().set(CorrelationIds.HEADER, correlation);
                  return super.writeWith(Mono.just(bufferFactory().wrap(bytes)));
                });
          }

          @Override
          public Mono<Void> writeAndFlushWith(
              Publisher<? extends Publisher<? extends DataBuffer>> body) {
            return writeWith(Flux.from(body).concatMap(Flux::from));
          }
        };
    return chain.filter(exchange.mutate().response(decorated).build());
  }

  private ErrorResponse sanitized(byte[] bytes, int status, String id) {
    if (status < 500) {
      try {
        ErrorResponse error = mapper.readValue(bytes, ErrorResponse.class);
        if (error.code() != null
            && error.code().matches("[A-Z][A-Z0-9_]{0,63}")
            && error.message() != null
            && error.message().length() <= 256
            && id.equals(error.correlationId())
            && error.details().size() <= 50
            && error.details().stream()
                .allMatch(detail ->
                    detail.field() != null
                        && detail.field().matches("[A-Za-z0-9_.\\[\\]-]{1,128}")
                        && detail.code() != null
                        && detail.code().matches("[A-Z][A-Z0-9_]{0,63}"))) {
          return error;
        }
      } catch (RuntimeException ignored) {
        // Unknown upstream bodies must never become public error messages.
      }
    }
    return HttpErrors.response(status, id);
  }
}
