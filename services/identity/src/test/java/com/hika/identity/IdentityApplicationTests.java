package com.hika.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hika.identity.transport.http.BootstrapProbeController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdentityApplicationTests extends HttpTestSupport {

  @Test
  void exposesOnlyBasicHealthByDefault() throws Exception {
    var response = request("GET", "/actuator/health");
    assertEquals(200, response.statusCode());
    assertTrue(response.body().contains("\"status\":\"UP\""));
  }

  @Test
  void doesNotRegisterBootstrapProbeByDefault() throws Exception {
    assertTrue(context.getBeansOfType(BootstrapProbeController.class).isEmpty());
    assertDenied(request("GET", "/api/v1/dev/identity/ping"));
  }

  @Test
  void rejectsInternalAndBusinessPaths() throws Exception {
    assertDenied(request("GET", "/internal/v1/probe"));
    assertDenied(request("GET", "/api/v1/orders"));
  }
}
