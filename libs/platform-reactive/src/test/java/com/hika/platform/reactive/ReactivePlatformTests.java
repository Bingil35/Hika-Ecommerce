package com.hika.platform.reactive;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.CorrelationIds;
import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.databind.json.JsonMapper;

class ReactivePlatformTests {
  @Test
  void isolatesCorrelationInReactorContextForConcurrentRequests() {
    var filter = new ReactiveCorrelationFilter("test-gateway", "test");
    String first = UUID.randomUUID().toString();
    String second = UUID.randomUUID().toString();
    var exchanges =
        List.of(first, second).stream()
            .map(id ->
                MockServerWebExchange.from(
                    MockServerHttpRequest.get("/fixture").header(CorrelationIds.HEADER, id)))
            .toList();
    Mono.when(
            exchanges.stream()
                .map(exchange ->
                    filter
                        .filter(
                            exchange,
                            forwarded ->
                                Mono.deferContextual(context -> {
                                  assertEquals(
                                      forwarded
                                          .getRequest()
                                          .getHeaders()
                                          .getFirst(CorrelationIds.HEADER),
                                      context.get(CorrelationIds.ATTRIBUTE));
                                  return Mono.empty();
                                }))
                        .subscribeOn(Schedulers.parallel()))
                .toList())
        .block(Duration.ofSeconds(5));
    assertEquals(
        first, exchanges.get(0).getResponse().getHeaders().getFirst(CorrelationIds.HEADER));
    assertEquals(
        second, exchanges.get(1).getResponse().getHeaders().getFirst(CorrelationIds.HEADER));
  }

  @Test
  void mapsUnavailableTimeoutAndUnexpectedExceptionsWithoutLeaks() {
    var mapper = JsonMapper.builder().build();
    var handler = new ReactiveErrorHandler(new ReactiveErrors(mapper));
    var exceptions =
        List.of(
            new ConnectException("synthetic-secret"),
            new TimeoutException("synthetic-secret"),
            new IllegalStateException("synthetic-secret"));
    var statuses = List.of(503, 504, 500);
    for (int index = 0; index < exceptions.size(); index++) {
      var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/fixture"));
      handler.handle(exchange, exceptions.get(index)).block(Duration.ofSeconds(5));
      assertEquals(statuses.get(index), exchange.getResponse().getStatusCode().value());
      String body = exchange.getResponse().getBodyAsString().block(Duration.ofSeconds(5));
      assertFalse(body.contains("synthetic-secret"));
      String id = mapper.readTree(body).path("correlation_id").asText();
      assertEquals(id, exchange.getResponse().getHeaders().getFirst(CorrelationIds.HEADER));
    }
  }
}
