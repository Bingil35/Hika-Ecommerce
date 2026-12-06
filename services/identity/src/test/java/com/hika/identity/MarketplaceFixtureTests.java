package com.hika.identity;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.CorrelationIds;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.profiles.active=integration-fixture",
      "HIKA_FIXTURE_CALLER_TOKEN=synthetic-caller-token-000000000000"
    })
class MarketplaceFixtureTests extends HttpTestSupport {
  private static final HttpServer GATEWAY;
  private static final AtomicReference<String> AUTHORIZATION = new AtomicReference<>();
  private static final AtomicBoolean UNAVAILABLE = new AtomicBoolean();

  static {
    try {
      GATEWAY = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      GATEWAY.createContext(
          "/internal/v1/dev/marketplace/ping",
          exchange -> {
            AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange
                .getResponseHeaders()
                .set(
                    CorrelationIds.HEADER,
                    exchange.getRequestHeaders().getFirst(CorrelationIds.HEADER));
            byte[] body =
                "{\"service\":\"marketplace\",\"status\":\"UP\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(UNAVAILABLE.get() ? 503 : 200, body.length);
            try (var output = exchange.getResponseBody()) {
              output.write(body);
            }
          });
      GATEWAY.start();
    } catch (Exception exception) {
      throw new ExceptionInInitializerError(exception);
    }
  }

  @DynamicPropertySource
  static void gateway(DynamicPropertyRegistry properties) {
    properties.add(
        "hika.fixture.internal-gateway-uri",
        () -> "http://127.0.0.1:" + GATEWAY.getAddress().getPort());
  }

  @AfterAll
  static void stop() {
    GATEWAY.stop(0);
  }

  @Test
  void callerUsesConfiguredGatewayAndCorrelation() throws Exception {
    String id = UUID.randomUUID().toString();
    var response =
        request(
            "GET", "/api/v1/dev/identity/marketplace-ping", Map.of(CorrelationIds.HEADER, id), "");
    assertEquals(200, response.statusCode());
    assertTrue(response.body().contains("\"upstream\":\"marketplace\""));
    assertEquals("Bearer synthetic-caller-token-000000000000", AUTHORIZATION.get());
    assertEquals(id, response.headers().firstValue(CorrelationIds.HEADER).orElseThrow());
  }

  @Test
  void gatewayFailureDoesNotBecomeSuccess() throws Exception {
    UNAVAILABLE.set(true);
    try {
      assertError(
          request("GET", "/api/v1/dev/identity/marketplace-ping"), 503, "DEPENDENCY_UNAVAILABLE");
    } finally {
      UNAVAILABLE.set(false);
    }
  }
}
