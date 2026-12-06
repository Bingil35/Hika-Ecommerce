package com.hika.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.CorrelationIds;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.profiles.active=gateway-internal,integration-fixture",
      "HIKA_FIXTURE_CALLER_TOKEN=synthetic-caller-token-000000000000",
      "HIKA_FIXTURE_UPSTREAM_TOKEN=synthetic-upstream-token-0000000000"
    })
class InternalFixtureListenerTests extends HttpTestSupport {
  private static final HttpServer OWNER;
  private static final AtomicReference<String> AUTHORIZATION = new AtomicReference<>();

  static {
    try {
      OWNER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      OWNER.createContext(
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
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
              output.write(body);
            }
          });
      OWNER.start();
    } catch (Exception exception) {
      throw new ExceptionInInitializerError(exception);
    }
  }

  @DynamicPropertySource
  static void owner(DynamicPropertyRegistry properties) {
    properties.add(
        "hika.gateway.marketplace-uri", () -> "http://127.0.0.1:" + OWNER.getAddress().getPort());
  }

  @AfterAll
  static void stop() {
    OWNER.stop(0);
  }

  @Test
  void onlyScopedCallerCanReachOwner() throws Exception {
    assertDenied(request("GET", "/internal/v1/dev/marketplace/ping"));
    assertDenied(
        request(
            "GET",
            "/internal/v1/dev/marketplace/ping",
            Map.of("Authorization", "Bearer synthetic-wrong-token-000000000"),
            ""));
    String id = UUID.randomUUID().toString();
    var response =
        request(
            "GET",
            "/internal/v1/dev/marketplace/ping",
            Map.of(
                "Authorization",
                "Bearer synthetic-caller-token-000000000000",
                CorrelationIds.HEADER,
                id),
            "");
    assertEquals(200, response.statusCode());
    assertEquals(id, response.headers().firstValue(CorrelationIds.HEADER).orElseThrow());
    assertEquals("Bearer synthetic-upstream-token-0000000000", AUTHORIZATION.get());
  }

  @Test
  void internalListenerDeniesOtherRoutesAndMethods() throws Exception {
    var auth = Map.of("Authorization", "Bearer synthetic-caller-token-000000000000");
    assertDenied(request("GET", "/api/v1/dev/identity/ping", auth, ""));
    assertDenied(request("GET", "/internal/v1/accounts/any/status", auth, ""));
    assertDenied(request("POST", "/internal/v1/dev/marketplace/ping", auth, ""));
  }
}
