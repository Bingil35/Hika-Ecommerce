package com.hika.identity.transport.http;

import com.hika.platform.core.ApiException;
import com.hika.platform.core.CorrelationIds;
import com.hika.platform.core.FixtureTokens;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
@Profile("integration-fixture")
public class MarketplaceFixtureController {
  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
  private final URI target;
  private final FixtureTokens credential;
  private final JsonMapper json;

  public MarketplaceFixtureController(
      @Value("${hika.fixture.internal-gateway-uri:http://internal-gateway:8080}") String gateway,
      @Value("${HIKA_FIXTURE_CALLER_TOKEN}") String token,
      JsonMapper json) {
    target = URI.create(gateway + "/internal/v1/dev/marketplace/ping");
    credential = new FixtureTokens(token);
    this.json = json;
  }

  @GetMapping("/api/v1/dev/identity/marketplace-ping")
  public Map<String, String> ping(HttpServletRequest incoming) {
    String id = (String) incoming.getAttribute(CorrelationIds.ATTRIBUTE);
    var request =
        HttpRequest.newBuilder(target)
            .timeout(Duration.ofSeconds(3))
            .header("Authorization", credential.bearer())
            .header(CorrelationIds.HEADER, id)
            .GET()
            .build();
    try {
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200
          || !id.equals(response.headers().firstValue(CorrelationIds.HEADER).orElse(null))
          || !"marketplace".equals(json.readTree(response.body()).path("service").asText())) {
        throw new ApiException(503, "DEPENDENCY_UNAVAILABLE", "Dependency is unavailable.");
      }
      return Map.of("caller", "identity", "upstream", "marketplace", "status", "UP");
    } catch (HttpTimeoutException exception) {
      throw new ApiException(504, "DEPENDENCY_TIMEOUT", "Dependency timed out.");
    } catch (IOException exception) {
      throw new ApiException(503, "DEPENDENCY_UNAVAILABLE", "Dependency is unavailable.");
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new ApiException(503, "DEPENDENCY_UNAVAILABLE", "Dependency is unavailable.");
    }
  }
}
