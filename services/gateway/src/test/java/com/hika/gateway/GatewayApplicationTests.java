package com.hika.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hika.gateway.configuration.BootstrapRoutes;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTests extends HttpTestSupport {

  @Test
  void exposesBasicHealth() throws Exception {
    var response = request("GET", "/actuator/health");
    assertEquals(200, response.statusCode());
    assertTrue(response.body().contains("\"status\":\"UP\""));
  }

  @Test
  void doesNotRegisterBootstrapRouteByDefault() throws Exception {
    assertTrue(context.getBeansOfType(BootstrapRoutes.class).isEmpty());
    assertDenied(request("GET", "/api/v1/dev/identity/ping"));
  }

  @Test
  void rejectsInternalAndBusinessPaths() throws Exception {
    assertDenied(request("GET", "/internal/v1/probe"));
    assertDenied(request("GET", "/api/v1/orders"));
  }
}
