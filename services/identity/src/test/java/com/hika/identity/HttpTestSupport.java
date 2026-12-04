package com.hika.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hika.platform.core.CorrelationIds;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.json.JsonMapper;

abstract class HttpTestSupport {
  @Autowired protected ApplicationContext context;

  private final HttpClient client =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  protected HttpResponse<String> request(String method, String path) throws Exception {
    return request(method, path, Map.of(), "");
  }

  protected HttpResponse<String> request(
      String method, String path, Map<String, String> headers, String body) throws Exception {
    int port = context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .timeout(Duration.ofSeconds(5))
            .method(
                method,
                body.isEmpty()
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body));
    headers.forEach(builder::header);
    return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  protected void assertDenied(HttpResponse<String> response) {
    assertTrue(
        response.statusCode() == 401 || response.statusCode() == 403,
        () -> "Expected security rejection, got " + response.statusCode());
    assertError(
        response,
        response.statusCode(),
        response.statusCode() == 401 ? "UNAUTHENTICATED" : "FORBIDDEN");
  }

  protected void assertError(HttpResponse<String> response, int status, String code) {
    assertEquals(status, response.statusCode());
    var json = JsonMapper.builder().build().readTree(response.body());
    assertEquals(code, json.path("code").asText());
    assertTrue(json.path("message").isTextual());
    assertTrue(json.path("details").isArray());
    assertEquals(4, json.size());
    String id = json.path("correlation_id").asText();
    assertTrue(CorrelationIds.isValid(id));
    assertEquals(id, response.headers().firstValue(CorrelationIds.HEADER).orElseThrow());
  }
}
