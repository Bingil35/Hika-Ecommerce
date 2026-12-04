package com.hika.platform.servlet;

import com.hika.platform.core.CorrelationIds;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

public final class ServletCorrelationFilter extends OncePerRequestFilter implements Ordered {
  private final Logger LOG = LoggerFactory.getLogger(ServletCorrelationFilter.class);
  private final String service;
  private final String environment;

  public ServletCorrelationFilter(String service, String environment) {
    this.service = service;
    this.environment = environment;
  }

  @Override
  public int getOrder() {
    return Ordered.HIGHEST_PRECEDENCE;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String id = CorrelationIds.resolve(Collections.list(request.getHeaders(CorrelationIds.HEADER)));
    request.setAttribute(CorrelationIds.ATTRIBUTE, id);
    response.setHeader(CorrelationIds.HEADER, id);
    String previous = MDC.get(CorrelationIds.MDC_KEY);
    MDC.put(CorrelationIds.MDC_KEY, id);
    long started = System.nanoTime();
    boolean failed = false;
    try {
      chain.doFilter(request, response);
    } catch (ServletException | IOException | RuntimeException exception) {
      failed = true;
      throw exception;
    } finally {
      LOG.atInfo()
          .addKeyValue("service_name", service)
          .addKeyValue("environment", environment)
          .addKeyValue(
              "operation_id",
              CorrelationIds.operation(request.getAttribute(CorrelationIds.OPERATION_ATTRIBUTE)))
          .addKeyValue("http_method", request.getMethod())
          .addKeyValue("http_status", failed ? 500 : response.getStatus())
          .addKeyValue("duration_ms", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started))
          .log("http_request_completed");
      if (previous == null) {
        MDC.remove(CorrelationIds.MDC_KEY);
      } else {
        MDC.put(CorrelationIds.MDC_KEY, previous);
      }
    }
  }
}
