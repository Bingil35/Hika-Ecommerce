package com.hika.platform.reactive;

import com.hika.platform.core.CorrelationIds;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

public final class ReactiveCorrelationFilter implements WebFilter, Ordered {
  private final Logger LOG = LoggerFactory.getLogger(ReactiveCorrelationFilter.class);
  private final String service;
  private final String environment;

  public ReactiveCorrelationFilter(String service, String environment) {
    this.service = service;
    this.environment = environment;
  }

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE;
  }

  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    String id =
        CorrelationIds.resolve(
            exchange.getRequest().getHeaders().getOrEmpty(CorrelationIds.HEADER));
    exchange.getAttributes().put(CorrelationIds.ATTRIBUTE, id);
    exchange.getResponse().getHeaders().set(CorrelationIds.HEADER, id);
    exchange
        .getResponse()
        .beforeCommit(() -> {
          exchange.getResponse().getHeaders().set(CorrelationIds.HEADER, id);
          return Mono.empty();
        });
    ServerWebExchange forwarded =
        exchange
            .mutate()
            .request(
                exchange
                    .getRequest()
                    .mutate()
                    .headers(headers -> headers.set(CorrelationIds.HEADER, id))
                    .build())
            .build();
    long started = System.nanoTime();
    return chain
        .filter(forwarded)
        .contextWrite(context -> context.put(CorrelationIds.ATTRIBUTE, id))
        .doFinally(signal -> {
          String previous = MDC.get(CorrelationIds.MDC_KEY);
          try {
            MDC.put(CorrelationIds.MDC_KEY, id);
            var status = exchange.getResponse().getStatusCode();
            LOG.atInfo()
                .addKeyValue("service_name", service)
                .addKeyValue("environment", environment)
                .addKeyValue(
                    "operation_id",
                    CorrelationIds.operation(
                        exchange.getAttribute(CorrelationIds.OPERATION_ATTRIBUTE)))
                .addKeyValue("http_method", exchange.getRequest().getMethod().name())
                .addKeyValue(
                    "http_status",
                    status == null
                        ? (signal == reactor.core.publisher.SignalType.ON_ERROR ? 500 : 200)
                        : status.value())
                .addKeyValue(
                    "duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started))
                .log("http_request_completed");
          } finally {
            if (previous == null) {
              MDC.remove(CorrelationIds.MDC_KEY);
            } else {
              MDC.put(CorrelationIds.MDC_KEY, previous);
            }
          }
        });
  }
}
