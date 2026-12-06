package com.hika.platform.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FixtureTokensTests {
  @Test
  void rejectsEmptyOrShortConfiguration() {
    assertThrows(IllegalArgumentException.class, () -> new FixtureTokens(""));
    assertThrows(IllegalArgumentException.class, () -> new FixtureTokens("short"));
  }

  @Test
  void matchesOnlyTheExactBearerCredential() {
    var token = new FixtureTokens("synthetic-fixture-token-0000000000");
    assertTrue(token.matches("Bearer synthetic-fixture-token-0000000000"));
    assertFalse(token.matches(null));
    assertFalse(token.matches("Bearer wrong"));
    assertFalse(token.matches("bearer synthetic-fixture-token-0000000000"));
  }
}
