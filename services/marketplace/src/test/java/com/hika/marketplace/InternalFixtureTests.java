package com.hika.marketplace;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.CorrelationIds;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.profiles.active=integration-fixture",
      "HIKA_FIXTURE_UPSTREAM_TOKEN=synthetic-upstream-token-0000000000"
    })
class InternalFixtureTests {
  @Value("${local.server.port}")
  int port;

  private HttpResponse<String> call(String method, String token) throws Exception {
    var request =
        HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + "/internal/v1/dev/marketplace/ping"))
            .timeout(Duration.ofSeconds(5))
            .header(CorrelationIds.HEADER, UUID.randomUUID().toString())
            .method(method, HttpRequest.BodyPublishers.noBody());
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void ownerRequiresItsOwnCredential() throws Exception {
    assertEquals(401, call("GET", null).statusCode());
    assertEquals(401, call("GET", "synthetic-caller-token-000000000000").statusCode());
    assertEquals(200, call("GET", "synthetic-upstream-token-0000000000").statusCode());
  }

  @Test
  void ownerDoesNotAllowWrites() throws Exception {
    assertTrue(call("POST", "synthetic-upstream-token-0000000000").statusCode() >= 400);
  }
}
