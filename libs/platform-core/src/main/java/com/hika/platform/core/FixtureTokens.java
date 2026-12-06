package com.hika.platform.core;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Credentials only for explicitly enabled, isolated integration fixtures. */
public final class FixtureTokens {
  private final String token;

  public FixtureTokens(String token) {
    if (token == null || !token.matches("[A-Za-z0-9_-]{32,256}")) {
      throw new IllegalArgumentException("Fixture token must have 32-256 URL-safe characters");
    }
    this.token = token;
  }

  public boolean matches(String authorization) {
    return authorization != null
        && MessageDigest.isEqual(
            bearer().getBytes(StandardCharsets.US_ASCII),
            authorization.getBytes(StandardCharsets.US_ASCII));
  }

  public String bearer() {
    return "Bearer " + token;
  }
}
