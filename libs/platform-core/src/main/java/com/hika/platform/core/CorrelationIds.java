package com.hika.platform.core;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CorrelationIds {
  public static final String HEADER = "X-Correlation-Id";
  public static final String ATTRIBUTE = CorrelationIds.class.getName();
  public static final String MDC_KEY = "correlation_id";
  public static final String OPERATION_ATTRIBUTE = "hika.operation-id";
  private static final Pattern UUID_PATTERN =
      Pattern.compile(
          "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

  private CorrelationIds() {}

  public static String resolve(List<String> values) {
    if (values != null && values.size() == 1 && isValid(values.getFirst())) {
      return UUID.fromString(values.getFirst()).toString();
    }
    return UUID.randomUUID().toString();
  }

  public static boolean isValid(String value) {
    return value != null && UUID_PATTERN.matcher(value).matches();
  }

  public static String operation(Object value) {
    return value instanceof String text && isValid(text) ? text : "none";
  }
}
