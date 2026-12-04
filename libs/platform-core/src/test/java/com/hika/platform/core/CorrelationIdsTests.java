package com.hika.platform.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CorrelationIdsTests {
  @Test
  void preservesCanonicalUuidAndNormalizesCase() {
    String id = UUID.randomUUID().toString();
    assertEquals(id, CorrelationIds.resolve(List.of(id.toUpperCase())));
  }

  @Test
  void replacesMissingRepeatedAndUnsafeIds() {
    for (var headers :
        List.of(
            List.<String>of(),
            List.of("email@example.invalid"),
            List.of("short"),
            List.of("bad\\r\\nvalue"),
            List.of(UUID.randomUUID().toString(), UUID.randomUUID().toString()),
            List.of("a".repeat(1000)))) {
      String id = CorrelationIds.resolve(headers);
      assertTrue(CorrelationIds.isValid(id));
      assertFalse(headers.contains(id));
    }
  }

  @Test
  void doesNotAcceptUntrustedOperationValues() {
    assertEquals("none", CorrelationIds.operation("buyer@example.invalid"));
    assertEquals("none", CorrelationIds.operation(null));
  }

  @Test
  void hidesUnexpectedServerMessages() {
    var body =
        HttpErrors.response(
            new ApiException(503, "UPSTREAM_ERROR", "synthetic password and provider details"),
            UUID.randomUUID().toString());
    assertEquals("DEPENDENCY_UNAVAILABLE", body.code());
    assertEquals("A dependency is unavailable.", body.message());
    assertFalse(body.message().contains("password"));
  }

  @Test
  void retainsClientSafeApplicationErrorsAndRejectsInvalidDescriptors() {
    var body =
        HttpErrors.response(
            new ApiException(409, "VERSION_CONFLICT", "The resource version changed."),
            UUID.randomUUID().toString());
    assertEquals("VERSION_CONFLICT", body.code());
    assertThrows(IllegalArgumentException.class, () -> new ApiException(200, "OK", "wrong status"));
    assertThrows(
        IllegalArgumentException.class, () -> new ApiException(400, "bad code", "wrong code"));
  }
}
