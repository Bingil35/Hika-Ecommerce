package com.hika.marketplace.transport.http;

import com.hika.platform.core.ApiException;
import com.hika.platform.core.FixtureTokens;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("integration-fixture")
public class InternalFixtureController {
  private final FixtureTokens credential;

  public InternalFixtureController(@Value("${HIKA_FIXTURE_UPSTREAM_TOKEN}") String token) {
    credential = new FixtureTokens(token);
  }

  @GetMapping("/internal/v1/dev/marketplace/ping")
  public Map<String, String> ping(HttpServletRequest request) {
    if (!credential.matches(request.getHeader("Authorization"))) {
      throw new ApiException(401, "UNAUTHENTICATED", "Authentication is required.");
    }
    return Map.of("service", "marketplace", "status", "UP");
  }
}
