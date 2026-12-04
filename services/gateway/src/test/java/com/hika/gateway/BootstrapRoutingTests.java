package com.hika.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hika.platform.core.CorrelationIds;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("bootstrap")
class BootstrapRoutingTests extends HttpTestSupport {
  private static final String PROBE = "/api/v1/dev/identity/ping";
  private static final String BODY = "{\"origin\":\"identity-stub\",\"status\":\"UP\"}";
  private static final AtomicInteger requests = new AtomicInteger();
  private static final AtomicInteger upstreamStatus = new AtomicInteger(200);
  private static final AtomicReference<String> lastCorrelation = new AtomicReference<>();
  private static final HttpServer upstream = createUpstream();

  private static HttpServer createUpstream() {
    try {
      HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext(
          PROBE,
          exchange -> {
            requests.incrementAndGet();
            lastCorrelation.set(exchange.getRequestHeaders().getFirst(CorrelationIds.HEADER));
            byte[] body = BODY.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("X-Test-Upstream", "identity-stub");
            exchange.sendResponseHeaders(upstreamStatus.get(), body.length);
            try (var output = exchange.getResponseBody()) {
              output.write(body);
            } finally {
              exchange.close();
            }
          });
      server.start();
      return server;
    } catch (IOException exception) {
      throw new IllegalStateException("Cannot start test Identity server", exception);
    }
  }

  @DynamicPropertySource
  static void upstreamAddress(DynamicPropertyRegistry properties) {
    properties.add(
        "hika.bootstrap.identity-uri", () -> "http://127.0.0.1:" + upstream.getAddress().getPort());
  }

  @AfterAll
  static void stopUpstream() {
    upstream.stop(0);
  }

  @Test
  void forwardsGetToIdentityWithoutChangingPathOrBody() throws Exception {
    int before = requests.get();
    var response = request("GET", PROBE);
    assertEquals(200, response.statusCode());
    assertEquals(BODY, response.body());
    assertEquals("identity-stub", response.headers().firstValue("X-Test-Upstream").orElse(""));
    assertEquals(before + 1, requests.get());
  }

  @Test
  void rejectsInternalAndUnlistedPathsWithoutCallingUpstream() throws Exception {
    int before = requests.get();
    assertDenied(request("GET", "/internal/v1/probe"));
    assertDenied(request("GET", "/api/v1/orders"));
    assertDenied(request("GET", "/actuator/env"));
    assertEquals(before, requests.get());
  }

  @Test
  void rejectsProbeMutationWithoutCallingUpstream() throws Exception {
    int before = requests.get();
    assertDenied(request("POST", PROBE));
    assertEquals(before, requests.get());
  }

  @Test
  void preservesUpstreamFailureInsteadOfReturningFakeSuccess() throws Exception {
    upstreamStatus.set(503);
    try {
      var response = request("GET", PROBE);
      assertError(response, 503, "DEPENDENCY_UNAVAILABLE");
      assertFalse(response.body().contains("identity-stub"));
    } finally {
      upstreamStatus.set(200);
    }
  }

  @Test
  void forwardsCorrelationAcrossTheGatewayHop() throws Exception {
    String id = UUID.randomUUID().toString();
    var response = request("GET", PROBE, Map.of(CorrelationIds.HEADER, id), "");
    assertEquals(200, response.statusCode());
    assertEquals(id, lastCorrelation.get());
    assertEquals(id, response.headers().firstValue(CorrelationIds.HEADER).orElseThrow());
  }

  @Test
  void replacesUnsafeCorrelationBeforeForwarding() throws Exception {
    var response =
        request("GET", PROBE, Map.of(CorrelationIds.HEADER, "buyer@example.invalid"), "");
    assertEquals(200, response.statusCode());
    String id = response.headers().firstValue(CorrelationIds.HEADER).orElseThrow();
    assertTrue(CorrelationIds.isValid(id));
    assertEquals(id, lastCorrelation.get());
  }
}
