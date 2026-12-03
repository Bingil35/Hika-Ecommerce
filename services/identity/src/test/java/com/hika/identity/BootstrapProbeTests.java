package com.hika.identity;

import com.hika.identity.transport.http.BootstrapProbeController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("bootstrap")
class BootstrapProbeTests extends HttpTestSupport {
    @Test
    void exposesIdentityProbeOnlyWithBootstrapProfile() throws Exception {
        assertEquals(1, context.getBeansOfType(BootstrapProbeController.class).size());
        var response = request("GET", "/api/v1/dev/identity/ping");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"service\":\"identity\""));
        assertTrue(response.body().contains("\"status\":\"UP\""));
    }

    @Test
    void rejectsProbeMutation() throws Exception {
        assertDenied(request("POST", "/api/v1/dev/identity/ping"));
    }

    @Test
    void keepsOtherPathsPrivateWithBootstrapProfile() throws Exception {
        assertDenied(request("GET", "/internal/v1/probe"));
        assertDenied(request("GET", "/api/v1/orders"));
        assertDenied(request("GET", "/actuator/env"));
    }
}
