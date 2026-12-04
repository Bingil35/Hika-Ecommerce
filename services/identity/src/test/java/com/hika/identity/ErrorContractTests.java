package com.hika.identity;

import static org.junit.jupiter.api.Assertions.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.hika.fixture.ErrorFixtureController;
import com.hika.platform.core.CorrelationIds;
import com.hika.platform.servlet.ServletCorrelationFilter;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({ErrorFixtureController.class, ErrorContractTests.FixtureSecurity.class})
class ErrorContractTests extends HttpTestSupport {
  @TestConfiguration(proxyBeanMethods = false)
  static class FixtureSecurity {
    @Bean
    @Order(-10)
    SecurityFilterChain fixtureOnly(HttpSecurity http) throws Exception {
      return http.securityMatcher("/__test/errors/**")
          .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
          .csrf(AbstractHttpConfigurer::disable)
          .build();
    }
  }

  @Test
  void malformedJsonReturnsSafe400() throws Exception {
    var response =
        request(
            "POST",
            "/__test/errors/validate",
            Map.of("Content-Type", "application/json"),
            "{broken");
    assertError(response, 400, "BAD_REQUEST");
    assertFalse(response.body().contains("broken"));
  }

  @Test
  void validationReturnsFieldCodesWithoutRejectedValues() throws Exception {
    var response =
        request(
            "POST",
            "/__test/errors/validate",
            Map.of("Content-Type", "application/json"),
            "{\"name\":\"\"}");
    assertError(response, 422, "VALIDATION_FAILED");
    assertTrue(response.body().contains("\"field\":\"name\""));
    assertTrue(response.body().contains("INVALID_VALUE"));
  }

  @Test
  void domainConflictKeepsSafeCode() throws Exception {
    assertError(request("GET", "/__test/errors/domain"), 409, "VERSION_CONFLICT");
  }

  @Test
  void dependencyFailureAndUnexpectedExceptionsHideDetails() throws Exception {
    var dependency = request("GET", "/__test/errors/dependency");
    assertError(dependency, 503, "DEPENDENCY_UNAVAILABLE");
    var unexpected = request("GET", "/__test/errors/unexpected");
    assertError(unexpected, 500, "INTERNAL_ERROR");
    assertFalse(dependency.body().contains("synthetic-secret"));
    assertFalse(unexpected.body().contains("synthetic-secret"));
  }

  @Test
  void preservesValidCorrelationAndReplacesUnsafeValues() throws Exception {
    String id = UUID.randomUUID().toString();
    var response = request("GET", "/__test/errors/domain", Map.of(CorrelationIds.HEADER, id), "");
    assertError(response, 409, "VERSION_CONFLICT");
    assertEquals(id, response.headers().firstValue(CorrelationIds.HEADER).orElseThrow());
    var unsafe =
        request(
            "GET",
            "/__test/errors/domain",
            Map.of(CorrelationIds.HEADER, "buyer@example.invalid"),
            "");
    assertError(unsafe, 409, "VERSION_CONFLICT");
    assertFalse(unsafe.body().contains("buyer@example.invalid"));
  }

  @Test
  void notFoundAndMethodErrorsAreNormalized() throws Exception {
    assertError(request("GET", "/__test/errors/missing"), 404, "NOT_FOUND");
    assertError(request("GET", "/__test/errors/validate"), 405, "METHOD_NOT_ALLOWED");
  }

  @Test
  void completionLogsContainCorrelationWithoutRequestSecrets() throws Exception {
    Logger logger = (Logger) LoggerFactory.getLogger(ServletCorrelationFilter.class);
    var events = new CopyOnWriteArrayList<ILoggingEvent>();
    var appender =
        new AppenderBase<ILoggingEvent>() {
          @Override
          protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            events.add(event);
          }
        };
    appender.start();
    logger.addAppender(appender);
    try {
      assertTrue(logger.isInfoEnabled());
      String id = UUID.randomUUID().toString();
      var response =
          request(
              "GET",
              "/__test/errors/unexpected?token=synthetic-query-private",
              Map.of(CorrelationIds.HEADER, id, "Authorization", "Bearer synthetic-header-private"),
              "");
      assertError(response, 500, "INTERNAL_ERROR");
      long deadline = System.nanoTime() + java.time.Duration.ofSeconds(2).toNanos();
      while (events.isEmpty() && System.nanoTime() < deadline) {
        Thread.sleep(10);
      }
      assertTrue(
          events.stream()
              .anyMatch(event ->
                  "http_request_completed".equals(event.getFormattedMessage())
                      && id.equals(event.getMDCPropertyMap().get(CorrelationIds.MDC_KEY))));
      String values =
          events.stream()
              .map(event ->
                  event.getFormattedMessage()
                      + event.getKeyValuePairs()
                      + event.getMDCPropertyMap())
              .toList()
              .toString();
      assertFalse(values.contains("synthetic-query-private"));
      assertFalse(values.contains("synthetic-header-private"));
      assertFalse(values.contains("synthetic-secret-provider-payload"));
    } finally {
      logger.detachAppender(appender);
      appender.stop();
    }
  }
}
