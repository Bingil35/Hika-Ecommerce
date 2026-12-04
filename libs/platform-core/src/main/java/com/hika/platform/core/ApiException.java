package com.hika.platform.core;

/** An application port may use this for a client-safe, server-defined error. */
public final class ApiException extends RuntimeException {
  private final int status;
  private final String code;

  public ApiException(int status, String code, String safeMessage) {
    super(safeMessage);
    if (status < 400
        || status > 599
        || code == null
        || !code.matches("[A-Z][A-Z0-9_]{0,63}")
        || safeMessage == null
        || safeMessage.isBlank()
        || safeMessage.length() > 256) {
      throw new IllegalArgumentException("Invalid API error descriptor");
    }
    this.status = status;
    this.code = code;
  }

  public int status() {
    return status;
  }

  public String code() {
    return code;
  }
}
