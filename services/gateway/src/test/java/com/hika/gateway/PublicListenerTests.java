package com.hika.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.gateway.configuration.BootstrapRoutes;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.profiles.active=gateway-public,bootstrap"})
class PublicListenerTests extends HttpTestSupport {
  @Test
  void publicProfileDoesNotEnableBootstrapOrInternalRoutes() throws Exception {
    assertTrue(context.getBeansOfType(BootstrapRoutes.class).isEmpty());
    assertDenied(request("GET", "/api/v1/dev/identity/ping"));
    assertDenied(request("GET", "/internal/v1/dev/marketplace/ping"));
    assertEquals(400, request("GET", "/internal%2Fv1%2Fdev%2Fmarketplace%2Fping").statusCode());
  }
}
