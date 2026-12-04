package com.hika.platform.servlet;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.CorrelationIds;
import jakarta.servlet.ServletException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ServletCorrelationFilterTests {
  @Test
  void restoresPreviousMdcAfterSuccessAndExceptions() throws Exception {
    var filter = new ServletCorrelationFilter("test-service", "test");
    String previous = UUID.randomUUID().toString();
    String incoming = UUID.randomUUID().toString();
    try {
      MDC.put(CorrelationIds.MDC_KEY, previous);
      var request = new MockHttpServletRequest("GET", "/fixture");
      request.addHeader(CorrelationIds.HEADER, incoming);
      var response = new MockHttpServletResponse();
      filter.doFilter(
          request, response, (req, res) -> assertEquals(incoming, MDC.get(CorrelationIds.MDC_KEY)));
      assertEquals(previous, MDC.get(CorrelationIds.MDC_KEY));
      assertEquals(incoming, response.getHeader(CorrelationIds.HEADER));
      var failing = new MockHttpServletRequest("GET", "/fixture");
      assertThrows(
          ServletException.class,
          () ->
              filter.doFilter(
                  failing,
                  new MockHttpServletResponse(),
                  (req, res) -> {
                    throw new ServletException("synthetic");
                  }));
      assertEquals(previous, MDC.get(CorrelationIds.MDC_KEY));
    } finally {
      MDC.remove(CorrelationIds.MDC_KEY);
    }
  }
}
